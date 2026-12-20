"""AWS Lambda API handler for RailGuard REST endpoints with strict schedule & weekday validation."""

import base64
import json
import logging
import re
from typing import Any
import uuid

from botocore.exceptions import ClientError

try:
    from .common import (
        WEEKDAY_FULL,
        WEEKDAY_SHORT,
        date_weekday_index,
        derive_status,
        from_dynamodb,
        get_table,
        shift_weekdays,
        today_ist_date,
        utc_now_iso,
    )
    from . import railcore_client
    from . import routing_engine
except ImportError:
    from common import (
        WEEKDAY_FULL,
        WEEKDAY_SHORT,
        date_weekday_index,
        derive_status,
        from_dynamodb,
        get_table,
        shift_weekdays,
        today_ist_date,
        utc_now_iso,
    )
    import railcore_client
    import routing_engine

logger = logging.getLogger(__name__)
logger.setLevel(logging.INFO)

CORS_HEADERS = {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Headers": "Content-Type,Authorization",
    "Access-Control-Allow-Methods": "GET,POST,OPTIONS",
    "Content-Type": "application/json",
}

_REQUIRED_LEG_FIELDS = ("train_number", "from_station", "to_station", "journey_date")
_TRIP_PATH_RE = re.compile(r"/trips/([^/]+?)(/simulate-delay|/select-route)?/?$")
_LEG_ALTERNATIVES_PATH_RE = re.compile(r"/trips/([^/]+?)/legs/(\d+)/alternatives/?$")
_TRAIN_PATH_RE = re.compile(r"/trains/([^/]+)/?$")
_STATUS_SEVERITY = {
    "CRITICAL": 5,
    "DELAYED": 4,
    "REROUTED": 3,
    "ON_TIME": 2,
    "SCHEDULED": 1,
    "COMPLETED": 0,
}


def _response(status_code: int, payload: Any) -> dict[str, Any]:
    """Build an API Gateway Lambda proxy response with CORS headers."""
    return {
        "statusCode": status_code,
        "headers": CORS_HEADERS,
        "body": json.dumps(from_dynamodb(payload)),
    }


def _parse_json_body(event: dict[str, Any], *, allow_empty: bool = False) -> dict[str, Any]:
    """Parse and validate a JSON object request body from an API Gateway event."""
    raw_body = event.get("body")
    if raw_body is None or raw_body == "":
        if allow_empty:
            return {}
        raise ValueError("Request body is required")

    if event.get("isBase64Encoded"):
        raw_body = base64.b64decode(raw_body).decode("utf-8")

    try:
        parsed = json.loads(raw_body)
    except (TypeError, json.JSONDecodeError) as exc:
        raise ValueError("Invalid JSON request body") from exc

    if not isinstance(parsed, dict):
        raise ValueError("Request body must be a JSON object")
    return parsed


def _validate_and_build_leg(index: int, raw_leg: dict[str, Any]) -> dict[str, Any]:
    """Strictly validate a leg against the train's stops and boarding weekday."""
    missing = [
        field
        for field in _REQUIRED_LEG_FIELDS
        if not isinstance(raw_leg.get(field), (str, int)) or not str(raw_leg[field]).strip()
    ]
    if missing:
        raise ValueError(f"Leg {index + 1} missing required fields: {', '.join(missing)}")

    train_number = str(raw_leg["train_number"]).strip()
    from_station = str(raw_leg["from_station"]).strip().upper()
    to_station = str(raw_leg["to_station"]).strip().upper()
    journey_date = str(raw_leg["journey_date"]).strip()

    try:
        journey_wd_idx = date_weekday_index(journey_date)
    except ValueError as exc:
        raise ValueError(
            f"Leg {index + 1} invalid journey_date '{journey_date}' (expected YYYY-MM-DD)"
        ) from exc

    schedule = railcore_client.get_train_schedule(train_number)
    if schedule is None:
        raise ValueError(f"Train {train_number} not found")

    stops = schedule.get("stops") or []
    stop_indices = {str(stop.get("code", "")).upper(): idx for idx, stop in enumerate(stops)}

    if from_station not in stop_indices:
        raise ValueError(f"Train {train_number} does not stop at {from_station}")
    if to_station not in stop_indices:
        raise ValueError(f"Train {train_number} does not stop at {to_station}")
    if stop_indices[from_station] >= stop_indices[to_station]:
        raise ValueError(
            f"Invalid station order: {to_station} comes before {from_station} on Train {train_number}"
        )

    from_stop = stops[stop_indices[from_station]]
    running_days = schedule.get("running_days") or list(WEEKDAY_SHORT)
    valid_days = from_stop.get("valid_boarding_days") or shift_weekdays(
        running_days,
        int(from_stop.get("day", 1) or 1) - 1,
    )
    journey_day_short = WEEKDAY_SHORT[journey_wd_idx]
    if journey_day_short not in valid_days:
        valid_full = [
            WEEKDAY_FULL[WEEKDAY_SHORT.index(d)]
            for d in valid_days
            if d in WEEKDAY_SHORT
        ]
        raise ValueError(
            f"Train {train_number} does not stop at {from_station} on "
            f"{WEEKDAY_FULL[journey_wd_idx]}. Valid boarding days at {from_station}: "
            f"{', '.join(valid_full)}."
        )

    today_ist = today_ist_date()
    is_future = journey_date > today_ist
    initial_status = "SCHEDULED" if is_future else "ON_TIME"
    initial_station = "Upcoming" if (is_future or index > 0) else "In Transit"
    boarding_metrics = railcore_client.compute_boarding_metrics(
        schedule["train_number"],
        from_station,
        live_status=None,
        fallback_delay=0,
    )

    return {
        "leg_index": index,
        "train_number": schedule["train_number"],
        "train_name": schedule["train_name"],
        "from_station": from_station,
        "to_station": to_station,
        "journey_date": journey_date,
        "valid_boarding_days": valid_days,
        "status": initial_status,
        "delay_minutes": 0,
        "current_delay_minutes": 0,
        "boarding_delay_minutes": 0,
        "boarding_delay_estimated": False,
        "estimated_boarding_time": boarding_metrics.get("estimated_boarding_time"),
        "current_station": initial_station,
        "simulated": False,
        "disruption_reason": None,
        "alternative_routes": [],
        "selected_route": None,
    }


def _ensure_legs(trip: dict[str, Any]) -> list[dict[str, Any]]:
    """Return normalized legs list, synthesizing leg 0 for legacy single-leg trips."""
    today_ist = today_ist_date()
    raw_legs = trip.get("legs")
    if isinstance(raw_legs, list) and raw_legs:
        normalized: list[dict[str, Any]] = []
        for idx, leg in enumerate(raw_legs):
            item = dict(leg)
            item.setdefault("leg_index", idx)
            j_date = str(item.get("journey_date", "")).strip()
            default_status = "SCHEDULED" if (j_date and j_date > today_ist) else "ON_TIME"
            item.setdefault("status", default_status)
            item.setdefault("delay_minutes", 0)
            item.setdefault("current_delay_minutes", int(item.get("delay_minutes", 0) or 0))
            item.setdefault("boarding_delay_minutes", int(item.get("delay_minutes", 0) or 0))
            item.setdefault("boarding_delay_estimated", True)
            if not item.get("estimated_boarding_time") and item.get("train_number") and item.get("from_station"):
                metrics = railcore_client.compute_boarding_metrics(
                    str(item["train_number"]),
                    str(item["from_station"]),
                    live_status=None,
                    fallback_delay=int(item.get("boarding_delay_minutes", 0) or 0),
                )
                item["estimated_boarding_time"] = metrics.get("estimated_boarding_time")
            item.setdefault(
                "current_station",
                "Upcoming" if (default_status == "SCHEDULED" or idx > 0) else "In Transit",
            )
            item.setdefault("simulated", bool(trip.get("simulated", False)))
            item.setdefault("alternative_routes", [])
            normalized.append(item)
        return normalized

    j_date = str(trip.get("journey_date", "")).strip()
    default_status = "SCHEDULED" if (j_date and j_date > today_ist) else "ON_TIME"
    return [
        {
            "leg_index": 0,
            "train_number": str(trip.get("train_number", "")).strip(),
            "train_name": trip.get("train_name") or f"Train {trip.get('train_number', '')}".strip(),
            "from_station": str(trip.get("from_station", "")).strip().upper(),
            "to_station": str(trip.get("to_station", "")).strip().upper(),
            "journey_date": j_date,
            "status": trip.get("status", default_status),
            "delay_minutes": int(trip.get("delay_minutes", 0) or 0),
            "current_station": "Upcoming" if default_status == "SCHEDULED" else "In Transit",
            "simulated": bool(trip.get("simulated", False)),
            "disruption_reason": trip.get("disruption_reason"),
            "alternative_routes": trip.get("alternative_routes") or [],
            "selected_route": trip.get("selected_route"),
        }
    ]


def _summarize_trip_from_legs(legs: list[dict[str, Any]]) -> tuple[str, int]:
    """Compute overall trip status and max delay across all sequential legs."""
    worst_status = "SCHEDULED" if all(l.get("status") == "SCHEDULED" for l in legs) else "ON_TIME"
    max_delay = 0
    for leg in legs:
        leg_status = str(leg.get("status", "ON_TIME")).upper()
        leg_delay = int(leg.get("delay_minutes", 0) or 0)
        if _STATUS_SEVERITY.get(leg_status, 1) > _STATUS_SEVERITY.get(worst_status, 1):
            worst_status = leg_status
        max_delay = max(max_delay, leg_delay)
    return worst_status, max_delay


def _handle_health() -> dict[str, Any]:
    return _response(200, {"status": "ok", "service": "railguard-api"})


def _handle_validate_train(train_number: str) -> dict[str, Any]:
    clean_train = str(train_number).strip()
    if not clean_train:
        return _response(400, {"valid": False, "error": "train_number is required"})

    schedule = railcore_client.get_train_schedule(clean_train)
    if schedule is None:
        return _response(404, {"valid": False, "error": f"Train {clean_train} not found"})

    return _response(
        200,
        {
            "valid": True,
            "train_number": schedule["train_number"],
            "train_name": schedule["train_name"],
            "running_days": schedule.get("running_days", []),
            "stops": schedule["stops"],
        },
    )


def _handle_list_trips() -> dict[str, Any]:
    trips_table = get_table("TRIPS_TABLE")
    items: list[dict[str, Any]] = []
    scan_kwargs: dict[str, Any] = {}

    while True:
        response = trips_table.scan(**scan_kwargs)
        items.extend(response.get("Items", []))
        last_key = response.get("LastEvaluatedKey")
        if not last_key:
            break
        scan_kwargs["ExclusiveStartKey"] = last_key

    trips = []
    for raw_item in items:
        trip = from_dynamodb(raw_item)
        trip["legs"] = _ensure_legs(trip)
        trips.append(trip)

    trips.sort(
        key=lambda item: str(item.get("updated_at") or item.get("created_at") or ""),
        reverse=True,
    )
    return _response(200, {"trips": trips, "count": len(trips)})


def _handle_create_trip(event: dict[str, Any]) -> dict[str, Any]:
    try:
        body = _parse_json_body(event)
    except ValueError as exc:
        return _response(400, {"error": str(exc)})

    raw_legs = body.get("legs")
    try:
        if raw_legs is not None:
            if not isinstance(raw_legs, list) or not raw_legs:
                raise ValueError("legs must be a non-empty list")
            legs = [_validate_and_build_leg(idx, leg) for idx, leg in enumerate(raw_legs)]
        else:
            legs = [_validate_and_build_leg(0, body)]
    except ValueError as exc:
        return _response(400, {"error": str(exc)})

    first_leg = legs[0]
    last_leg = legs[-1]
    raw_name = body.get("trip_name")
    trip_name = (
        str(raw_name).strip()
        if isinstance(raw_name, str) and raw_name.strip()
        else f"{first_leg['from_station']} to {last_leg['to_station']}"
    )

    overall_status, max_delay = _summarize_trip_from_legs(legs)
    now = utc_now_iso()
    trip_item: dict[str, Any] = {
        "trip_id": str(uuid.uuid4()),
        "trip_name": trip_name,
        "train_number": first_leg["train_number"],
        "train_name": first_leg["train_name"],
        "from_station": first_leg["from_station"],
        "to_station": last_leg["to_station"],
        "journey_date": first_leg["journey_date"],
        "legs": legs,
        "status": overall_status,
        "delay_minutes": max_delay,
        "simulated": False,
        "created_at": now,
        "updated_at": now,
    }

    user_id = body.get("user_id")
    if user_id is not None and str(user_id).strip():
        trip_item["user_id"] = str(user_id).strip()

    trips_table = get_table("TRIPS_TABLE")
    trips_table.put_item(Item=trip_item)
    return _response(201, trip_item)


def _handle_get_trip(trip_id: str) -> dict[str, Any]:
    trips_table = get_table("TRIPS_TABLE")
    result = trips_table.get_item(Key={"trip_id": trip_id})
    trip = result.get("Item")
    if not trip:
        return _response(404, {"error": "Trip not found", "trip_id": trip_id})

    trip_data = from_dynamodb(trip)
    legs = _ensure_legs(trip_data)
    today_ist = today_ist_date()

    target_leg = next(
        (leg for leg in legs if leg.get("status") not in {"REROUTED", "COMPLETED"}),
        legs[0],
    )
    target_date = str(target_leg.get("journey_date", "")).strip()

    if target_date > today_ist:
        # Future-dated trip: do not poll live RailCore status before journey day.
        if target_leg.get("status") not in {"REROUTED", "COMPLETED"} and not target_leg.get("simulated"):
            target_leg["status"] = "SCHEDULED"
            target_leg["delay_minutes"] = 0
            target_leg["current_delay_minutes"] = 0
            target_leg["boarding_delay_minutes"] = 0
            target_leg["boarding_delay_estimated"] = False
            target_leg["current_station"] = "Upcoming"
        trip_data["live_status"] = None
    else:
        live_status = railcore_client.get_live_status(
            target_leg["train_number"],
            target_date,
        )
        if (
            not target_leg.get("simulated")
            and target_leg.get("status") != "REROUTED"
            and not live_status.get("unavailable")
        ):
            if live_status.get("current_station"):
                target_leg["current_station"] = live_status["current_station"]
            if target_date == today_ist and live_status.get("status") in {"ON_TIME", "DELAYED", "CRITICAL"}:
                live_delay = int(live_status.get("delay_minutes", 0) or 0)
                target_leg["delay_minutes"] = live_delay
                target_leg["status"] = derive_status(live_delay)
            metrics = railcore_client.compute_boarding_metrics(
                target_leg["train_number"],
                target_leg["from_station"],
                live_status=live_status,
                fallback_delay=int(target_leg.get("delay_minutes", 0) or 0),
            )
            target_leg.update(metrics)
        trip_data["live_status"] = live_status

    overall_status, max_delay = _summarize_trip_from_legs(legs)
    trip_data["legs"] = legs
    trip_data["status"] = overall_status
    trip_data["delay_minutes"] = max_delay
    return _response(200, trip_data)


def _handle_simulate_delay(trip_id: str, event: dict[str, Any]) -> dict[str, Any]:
    try:
        body = _parse_json_body(event, allow_empty=True)
    except ValueError as exc:
        return _response(400, {"error": str(exc)})

    raw_delay = body.get("delay_minutes", 60)
    if isinstance(raw_delay, bool) or not isinstance(raw_delay, (int, float)):
        return _response(400, {"error": "delay_minutes must be a non-negative integer"})

    delay_minutes = int(raw_delay)
    if delay_minutes < 0:
        return _response(400, {"error": "delay_minutes must be a non-negative integer"})

    raw_leg_index = body.get("leg_index", 0)
    if isinstance(raw_leg_index, bool) or not isinstance(raw_leg_index, int) or raw_leg_index < 0:
        return _response(400, {"error": "leg_index must be a non-negative integer"})

    trips_table = get_table("TRIPS_TABLE")
    existing = trips_table.get_item(Key={"trip_id": trip_id}).get("Item")
    if not existing:
        return _response(404, {"error": "Trip not found", "trip_id": trip_id})

    existing_clean = from_dynamodb(existing)
    legs = _ensure_legs(existing_clean)
    if raw_leg_index >= len(legs):
        return _response(400, {"error": f"leg_index {raw_leg_index} out of range"})

    target_leg = legs[raw_leg_index]
    has_upcoming_legs = raw_leg_index < len(legs) - 1
    leg_status = derive_status(delay_minutes)
    train_number = str(target_leg.get("train_number", "")).strip()

    alternative_routes, recovery_message = routing_engine.find_alternative_routes(
        target_leg["from_station"],
        target_leg["to_station"],
        delay_minutes,
        current_train_number=train_number,
        journey_date=str(target_leg.get("journey_date", "")),
        prioritize_connection=has_upcoming_legs,
    )
    custom_reason = body.get("disruption_reason")
    disruption_reason = (
        str(custom_reason).strip()
        if isinstance(custom_reason, str) and custom_reason.strip()
        else routing_engine.generate_disruption_reason(
            target_leg["from_station"],
            target_leg["to_station"],
            delay_minutes,
            train_number=train_number,
            has_connecting_legs=has_upcoming_legs,
        )
    )

    target_leg["status"] = leg_status
    target_leg["delay_minutes"] = delay_minutes
    target_leg["simulated"] = True
    target_leg["disruption_reason"] = disruption_reason
    target_leg["alternative_routes"] = alternative_routes
    target_leg["recovery_message"] = recovery_message
    target_leg["selected_route"] = None

    overall_status, max_delay = _summarize_trip_from_legs(legs)
    now = utc_now_iso()

    try:
        updated = trips_table.update_item(
            Key={"trip_id": trip_id},
            UpdateExpression=(
                "SET legs = :legs, #status = :status, delay_minutes = :delay, "
                "disruption_reason = :reason, alternative_routes = :routes, "
                "recovery_message = :rec_msg, simulated = :sim, updated_at = :updated "
                "REMOVE selected_route"
            ),
            ExpressionAttributeNames={"#status": "status"},
            ExpressionAttributeValues={
                ":legs": legs,
                ":status": overall_status,
                ":delay": max_delay,
                ":reason": disruption_reason,
                ":routes": alternative_routes,
                ":rec_msg": recovery_message,
                ":sim": True,
                ":updated": now,
            },
            ConditionExpression="attribute_exists(trip_id)",
            ReturnValues="ALL_NEW",
        )
    except ClientError as exc:
        if exc.response.get("Error", {}).get("Code") == "ConditionalCheckFailedException":
            return _response(404, {"error": "Trip not found", "trip_id": trip_id})
        raise

    return _response(200, updated["Attributes"])


def _handle_get_leg_alternatives(trip_id: str, leg_index_raw: str) -> dict[str, Any]:
    try:
        leg_index = int(leg_index_raw)
    except (TypeError, ValueError):
        return _response(400, {"error": "leg_index must be a non-negative integer"})
    if leg_index < 0:
        return _response(400, {"error": "leg_index must be a non-negative integer"})

    trips_table = get_table("TRIPS_TABLE")
    existing = trips_table.get_item(Key={"trip_id": trip_id}).get("Item")
    if not existing:
        return _response(404, {"error": "Trip not found", "trip_id": trip_id})

    existing_clean = from_dynamodb(existing)
    legs = _ensure_legs(existing_clean)
    if leg_index >= len(legs):
        return _response(400, {"error": f"leg_index {leg_index} out of range"})

    target_leg = legs[leg_index]
    target_date = str(target_leg.get("journey_date", "")).strip()
    today_ist = today_ist_date()
    has_upcoming_legs = leg_index < len(legs) - 1

    earliest_boarding_date = target_date
    earliest_boarding_hhmm: str | None = None
    earliest_cutoff_min: int | None = None

    if leg_index > 0:
        prev_leg = legs[leg_index - 1]
        earliest_boarding_date, prev_arr_min, earliest_boarding_hhmm = (
            routing_engine.compute_previous_leg_earliest_boarding(prev_leg, today_ist)
        )
        if target_date < earliest_boarding_date:
            empty_msg = (
                f"No upcoming real trains available after Leg {leg_index} arrival on this date."
            )
            routes: list[dict[str, Any]] = []
            recovery_message: str | None = empty_msg
        else:
            if target_date == earliest_boarding_date:
                earliest_cutoff_min = prev_arr_min
            else:
                earliest_cutoff_min = 0

            leg_delay = int(target_leg.get("delay_minutes", 0) or 0)
            routes, recovery_message = routing_engine.find_alternative_routes(
                target_leg["from_station"],
                target_leg["to_station"],
                leg_delay,
                current_train_number=str(target_leg.get("train_number", "")).strip(),
                journey_date=target_date,
                prioritize_connection=has_upcoming_legs,
                earliest_boarding_minutes=earliest_cutoff_min,
                require_faster=(leg_delay > 0),
                empty_message_override=(
                    f"No upcoming real trains available after Leg {leg_index} arrival on this date."
                ),
            )
    else:
        leg_delay = int(target_leg.get("delay_minutes", 0) or 0)
        routes, recovery_message = routing_engine.find_alternative_routes(
            target_leg["from_station"],
            target_leg["to_station"],
            leg_delay,
            current_train_number=str(target_leg.get("train_number", "")).strip(),
            journey_date=target_date,
            prioritize_connection=has_upcoming_legs,
            require_faster=(leg_delay > 0),
        )

    # Persist discovered alternatives on the target leg so select-route can pick them.
    target_leg["alternative_routes"] = routes
    target_leg["recovery_message"] = recovery_message
    now = utc_now_iso()
    try:
        trips_table.update_item(
            Key={"trip_id": trip_id},
            UpdateExpression="SET legs = :legs, updated_at = :updated",
            ExpressionAttributeValues={
                ":legs": legs,
                ":updated": now,
            },
            ConditionExpression="attribute_exists(trip_id)",
        )
    except ClientError:
        logger.warning("Failed persisting leg %s alternatives for trip %s", leg_index, trip_id)

    return _response(
        200,
        {
            "trip_id": trip_id,
            "leg_index": leg_index,
            "earliest_boarding_date": earliest_boarding_date,
            "earliest_boarding_time": earliest_boarding_hhmm,
            "alternative_routes": routes,
            "recovery_message": recovery_message,
        },
    )


def _handle_select_route(trip_id: str, event: dict[str, Any]) -> dict[str, Any]:
    try:
        body = _parse_json_body(event)
    except ValueError as exc:
        return _response(400, {"error": str(exc)})

    raw_route_id = body.get("route_id")
    if not isinstance(raw_route_id, str) or not raw_route_id.strip():
        return _response(400, {"error": "route_id is required"})
    route_id = raw_route_id.strip()

    raw_leg_index = body.get("leg_index", 0)
    if isinstance(raw_leg_index, bool) or not isinstance(raw_leg_index, int) or raw_leg_index < 0:
        return _response(400, {"error": "leg_index must be a non-negative integer"})

    trips_table = get_table("TRIPS_TABLE")
    existing = trips_table.get_item(Key={"trip_id": trip_id}).get("Item")
    if not existing:
        return _response(404, {"error": "Trip not found", "trip_id": trip_id})

    existing_clean = from_dynamodb(existing)
    legs = _ensure_legs(existing_clean)
    if raw_leg_index >= len(legs):
        return _response(400, {"error": f"leg_index {raw_leg_index} out of range"})

    target_leg = legs[raw_leg_index]
    alternatives = target_leg.get("alternative_routes") or existing_clean.get("alternative_routes") or []
    selected = next(
        (route for route in alternatives if isinstance(route, dict) and route.get("route_id") == route_id),
        None,
    )
    if selected is None:
        return _response(
            404,
            {"error": "Alternative route not found for trip leg", "route_id": route_id},
        )

    target_leg["selected_route"] = selected
    target_leg["status"] = "REROUTED"
    target_leg["simulated"] = True
    if selected.get("via_hub"):
        target_leg["current_station"] = f"Via {selected['via_hub']}"
    else:
        target_leg["current_station"] = "Rerouted"

    overall_status, max_delay = _summarize_trip_from_legs(legs)
    now = utc_now_iso()

    try:
        updated = trips_table.update_item(
            Key={"trip_id": trip_id},
            UpdateExpression=(
                "SET legs = :legs, selected_route = :route, #status = :status, "
                "delay_minutes = :delay, simulated = :sim, updated_at = :updated"
            ),
            ExpressionAttributeNames={"#status": "status"},
            ExpressionAttributeValues={
                ":legs": legs,
                ":route": selected,
                ":status": overall_status,
                ":delay": max_delay,
                ":sim": True,
                ":updated": now,
            },
            ConditionExpression="attribute_exists(trip_id)",
            ReturnValues="ALL_NEW",
        )
    except ClientError as exc:
        if exc.response.get("Error", {}).get("Code") == "ConditionalCheckFailedException":
            return _response(404, {"error": "Trip not found", "trip_id": trip_id})
        raise

    return _response(200, updated["Attributes"])


def _extract_route(event: dict[str, Any]) -> tuple[str, str, dict[str, str]]:
    """Return (http_method, normalized_route, path_params) from REST or HTTP API events."""
    method = (
        event.get("httpMethod")
        or event.get("requestContext", {}).get("http", {}).get("method", "")
    ).upper()
    resource = event.get("resource") or ""
    path = event.get("path") or event.get("rawPath") or ""
    path_params = dict(event.get("pathParameters") or {})

    if resource:
        return method, resource, path_params

    clean_path = path.rstrip("/") or "/"
    if clean_path.endswith("/health"):
        return method, "/health", path_params
    if clean_path.endswith("/trains/validate"):
        return method, "/trains/validate", path_params
    if clean_path.endswith("/trips"):
        return method, "/trips", path_params

    train_match = _TRAIN_PATH_RE.search(clean_path)
    if train_match:
        path_params.setdefault("train_number", train_match.group(1))
        return method, "/trains/{train_number}", path_params

    leg_alt_match = _LEG_ALTERNATIVES_PATH_RE.search(clean_path)
    if leg_alt_match:
        path_params.setdefault("trip_id", leg_alt_match.group(1))
        path_params.setdefault("leg_index", leg_alt_match.group(2))
        return method, "/trips/{trip_id}/legs/{leg_index}/alternatives", path_params

    trip_match = _TRIP_PATH_RE.search(clean_path)
    if trip_match:
        path_params.setdefault("trip_id", trip_match.group(1))
        action = trip_match.group(2)
        if action == "/simulate-delay":
            return method, "/trips/{trip_id}/simulate-delay", path_params
        if action == "/select-route":
            return method, "/trips/{trip_id}/select-route", path_params
        return method, "/trips/{trip_id}", path_params

    return method, clean_path, path_params


def lambda_handler(event: dict[str, Any], context: Any) -> dict[str, Any]:
    """Main AWS Lambda entrypoint for RailGuard API Gateway requests."""
    method, route, path_params = _extract_route(event)

    if method == "OPTIONS":
        return _response(200, {})

    try:
        if method == "GET" and route == "/health":
            return _handle_health()
        if method == "GET" and route == "/trains/validate":
            query_params = event.get("queryStringParameters") or {}
            return _handle_validate_train(query_params.get("train_number", ""))
        if method == "GET" and route == "/trains/{train_number}":
            return _handle_validate_train(path_params.get("train_number", ""))
        if method == "GET" and route == "/trips":
            return _handle_list_trips()
        if method == "POST" and route == "/trips":
            return _handle_create_trip(event)
        if method == "GET" and route == "/trips/{trip_id}" and path_params.get("trip_id"):
            return _handle_get_trip(path_params["trip_id"])
        if (
            method == "GET"
            and route == "/trips/{trip_id}/legs/{leg_index}/alternatives"
            and path_params.get("trip_id")
            and path_params.get("leg_index") is not None
        ):
            return _handle_get_leg_alternatives(
                path_params["trip_id"],
                path_params["leg_index"],
            )
        if method == "POST" and route == "/trips/{trip_id}/simulate-delay" and path_params.get("trip_id"):
            return _handle_simulate_delay(path_params["trip_id"], event)
        if method == "POST" and route == "/trips/{trip_id}/select-route" and path_params.get("trip_id"):
            return _handle_select_route(path_params["trip_id"], event)
        return _response(404, {"error": f"Route not found: {method} {route}"})
    except Exception:
        logger.exception("Unhandled error handling %s %s", method, route)
        return _response(500, {"error": "Internal server error"})
