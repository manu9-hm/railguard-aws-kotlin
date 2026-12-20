"""Scheduled EventBridge watchdog poller for date-aware active RailGuard trips."""

import logging
from typing import Any

from boto3.dynamodb.conditions import Attr
from botocore.exceptions import ClientError

try:
    from .common import derive_status, from_dynamodb, get_table, today_ist_date, utc_now_iso
    from . import railcore_client
    from . import routing_engine
except ImportError:
    from common import derive_status, from_dynamodb, get_table, today_ist_date, utc_now_iso
    import railcore_client
    import routing_engine

logger = logging.getLogger(__name__)
logger.setLevel(logging.INFO)

_AUTO_RECOVERY_DELAY_THRESHOLD_MINUTES = 45
_STATUS_SEVERITY = {
    "CRITICAL": 5,
    "DELAYED": 4,
    "REROUTED": 3,
    "ON_TIME": 2,
    "SCHEDULED": 1,
    "COMPLETED": 0,
}


def _scan_active_trips(trips_table) -> list[dict[str, Any]]:
    """Scan TripsTable for trips that are not COMPLETED/REROUTED and not simulated."""
    filter_expr = (
        Attr("status").ne("COMPLETED")
        & Attr("status").ne("REROUTED")
        & (Attr("simulated").not_exists() | Attr("simulated").eq(False))
    )

    items: list[dict[str, Any]] = []
    scan_kwargs: dict[str, Any] = {"FilterExpression": filter_expr}

    while True:
        response = trips_table.scan(**scan_kwargs)
        items.extend(response.get("Items", []))
        last_key = response.get("LastEvaluatedKey")
        if not last_key:
            break
        scan_kwargs["ExclusiveStartKey"] = last_key

    return items


def lambda_handler(event: dict[str, Any], context: Any) -> dict[str, Any]:
    """Poll live status every 5 minutes only for legs whose journey_date == today (IST)."""
    trips_table = get_table("TRIPS_TABLE")
    active_trips = _scan_active_trips(trips_table)

    if not active_trips:
        logger.info("Watchdog poller found no active non-simulated trips")
        return {"status": "ok", "checked_trips": 0, "unique_trains": 0, "updated_trips": 0}

    today_ist = today_ist_date()

    # Deduplicate by (train_number, journey_date) ONLY for legs running today (IST).
    train_statuses: dict[tuple[str, str], dict[str, Any]] = {}
    for raw_trip in active_trips:
        trip = from_dynamodb(raw_trip)
        legs = trip.get("legs") if isinstance(trip.get("legs"), list) and trip.get("legs") else [trip]
        for leg in legs:
            if leg.get("simulated") or leg.get("status") == "REROUTED":
                continue
            train_number = str(leg.get("train_number", "")).strip()
            journey_date = str(leg.get("journey_date", "")).strip()
            if not train_number or journey_date != today_ist:
                continue
            key = (train_number, journey_date)
            if key not in train_statuses:
                train_statuses[key] = railcore_client.get_live_status(train_number, journey_date)

    checked_at = utc_now_iso()
    updated_count = 0

    for raw_trip in active_trips:
        trip = from_dynamodb(raw_trip)
        trip_id = trip.get("trip_id")
        if not trip_id:
            continue

        raw_legs = trip.get("legs")
        if isinstance(raw_legs, list) and raw_legs:
            max_delay = 0
            worst_status = "SCHEDULED" if all(
                str(l.get("journey_date", "")).strip() > today_ist for l in raw_legs
            ) else "ON_TIME"
            top_disruption_reason = trip.get("disruption_reason")
            top_alternatives = trip.get("alternative_routes") or []
            top_recovery_message = trip.get("recovery_message")
            trip_changed = False

            for idx, leg in enumerate(raw_legs):
                if leg.get("simulated") or leg.get("status") == "REROUTED":
                    leg_status = str(leg.get("status", "ON_TIME")).upper()
                    leg_delay = int(leg.get("delay_minutes", 0) or 0)
                    max_delay = max(max_delay, leg_delay)
                    if _STATUS_SEVERITY.get(leg_status, 1) > _STATUS_SEVERITY.get(worst_status, 1):
                        worst_status = leg_status
                    continue

                j_date = str(leg.get("journey_date", "")).strip()
                if j_date > today_ist:
                    if leg.get("status") != "SCHEDULED" or leg.get("delay_minutes", 0) != 0:
                        leg["status"] = "SCHEDULED"
                        leg["delay_minutes"] = 0
                        leg["current_station"] = "Upcoming"
                        trip_changed = True
                    continue

                if j_date != today_ist:
                    continue

                t_num = str(leg.get("train_number", "")).strip()
                live = train_statuses.get((t_num, j_date))
                if live is None or live.get("unavailable"):
                    continue

                leg_delay = int(live.get("delay_minutes", 0) or 0)
                leg_status = derive_status(leg_delay)
                leg["delay_minutes"] = leg_delay
                leg["status"] = leg_status
                if live.get("current_station"):
                    leg["current_station"] = live["current_station"]
                metrics = railcore_client.compute_boarding_metrics(
                    t_num,
                    leg.get("from_station", ""),
                    live_status=live,
                    fallback_delay=leg_delay,
                )
                leg.update(metrics)

                if leg_delay >= _AUTO_RECOVERY_DELAY_THRESHOLD_MINUTES:
                    has_upcoming = idx < len(raw_legs) - 1
                    routes, rec_msg = routing_engine.find_alternative_routes(
                        leg["from_station"],
                        leg["to_station"],
                        leg_delay,
                        current_train_number=t_num,
                        journey_date=j_date,
                        prioritize_connection=has_upcoming,
                    )
                    reason = routing_engine.generate_disruption_reason(
                        leg["from_station"],
                        leg["to_station"],
                        leg_delay,
                        train_number=t_num,
                        has_connecting_legs=has_upcoming,
                    )
                    leg["alternative_routes"] = routes
                    leg["recovery_message"] = rec_msg
                    leg["disruption_reason"] = reason
                    top_alternatives = routes
                    top_recovery_message = rec_msg
                    top_disruption_reason = reason
                else:
                    leg["alternative_routes"] = []
                    leg["recovery_message"] = None
                    leg["disruption_reason"] = None

                max_delay = max(max_delay, leg_delay)
                if _STATUS_SEVERITY.get(leg_status, 1) > _STATUS_SEVERITY.get(worst_status, 1):
                    worst_status = leg_status
                trip_changed = True

            if not trip_changed:
                continue

            update_expr = (
                "SET legs = :legs, delay_minutes = :delay, #status = :status, "
                "alternative_routes = :routes, recovery_message = :rec_msg, "
                "disruption_reason = :reason, last_checked_at = :checked, updated_at = :checked"
            )
            expr_values = {
                ":legs": raw_legs,
                ":delay": max_delay,
                ":status": worst_status,
                ":routes": top_alternatives,
                ":rec_msg": top_recovery_message,
                ":reason": top_disruption_reason,
                ":checked": checked_at,
            }
        else:
            train_number = str(trip.get("train_number", "")).strip()
            journey_date = str(trip.get("journey_date", "")).strip()
            if journey_date > today_ist:
                continue
            if journey_date != today_ist:
                continue

            live_status = train_statuses.get((train_number, journey_date))
            if live_status is None or live_status.get("unavailable"):
                continue

            delay_minutes = int(live_status.get("delay_minutes", 0) or 0)
            new_status = derive_status(delay_minutes)
            routes: list[dict[str, Any]] = []
            rec_msg = None
            reason = None
            if delay_minutes >= _AUTO_RECOVERY_DELAY_THRESHOLD_MINUTES:
                routes, rec_msg = routing_engine.find_alternative_routes(
                    trip.get("from_station", ""),
                    trip.get("to_station", ""),
                    delay_minutes,
                    current_train_number=train_number,
                    journey_date=journey_date,
                    prioritize_connection=False,
                )
                reason = routing_engine.generate_disruption_reason(
                    trip.get("from_station", ""),
                    trip.get("to_station", ""),
                    delay_minutes,
                    train_number=train_number,
                    has_connecting_legs=False,
                )

            update_expr = (
                "SET delay_minutes = :delay, #status = :status, "
                "alternative_routes = :routes, recovery_message = :rec_msg, "
                "disruption_reason = :reason, last_checked_at = :checked, updated_at = :checked"
            )
            expr_values = {
                ":delay": delay_minutes,
                ":status": new_status,
                ":routes": routes,
                ":rec_msg": rec_msg,
                ":reason": reason,
                ":checked": checked_at,
            }

        try:
            trips_table.update_item(
                Key={"trip_id": trip_id},
                UpdateExpression=update_expr,
                ExpressionAttributeNames={"#status": "status"},
                ExpressionAttributeValues=expr_values,
            )
            updated_count += 1
        except ClientError:
            logger.exception("Failed updating trip %s during poll", trip_id)

    summary = {
        "status": "ok",
        "checked_trips": len(active_trips),
        "unique_trains": len(train_statuses),
        "updated_trips": updated_count,
    }
    logger.info("Watchdog poll complete: %s", summary)
    return summary
