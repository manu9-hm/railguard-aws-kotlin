"""RailCore live train schedule, between-stations, and status client with DynamoDB caching."""

import logging
import os
import time
from typing import Any

from botocore.exceptions import BotoCoreError, ClientError
import requests

try:
    from .common import (
        derive_status,
        from_dynamodb,
        get_table,
        normalize_running_days,
        shift_weekdays,
        utc_now_iso,
    )
    from . import train_catalog
except ImportError:
    from common import (
        derive_status,
        from_dynamodb,
        get_table,
        normalize_running_days,
        shift_weekdays,
        utc_now_iso,
    )
    import train_catalog

logger = logging.getLogger(__name__)

LIVE_CACHE_TTL_SECONDS = 300
SCHEDULE_CACHE_TTL_SECONDS = 3600
REQUEST_TIMEOUT_SECONDS = 5
DEFAULT_RAILCORE_BASE_URL = "https://ir.railcore.tech/v1"


def _railcore_headers(api_key: str) -> dict[str, str]:
    return {
        "X-RailCore-Key": api_key,
        "Accept": "application/json",
    }


def _parse_hhmm_to_minutes(hhmm: str) -> int | None:
    raw = str(hhmm).strip()
    if "T" in raw:
        raw = raw.split("T", 1)[1]
    parts = raw.split(":")
    if len(parts) < 2:
        return None
    try:
        hours = int(parts[0])
        minutes = int(parts[1][:2])
        return hours * 60 + minutes
    except ValueError:
        return None


def _extract_hhmm(raw_time: str | None) -> str | None:
    mins = _parse_hhmm_to_minutes(raw_time or "")
    if mins is None:
        return None
    mins = mins % 1440
    return f"{mins // 60:02d}:{mins % 60:02d}"


def _add_minutes_hhmm(hhmm: str | None, delta_minutes: int) -> str | None:
    mins = _parse_hhmm_to_minutes(hhmm or "")
    if mins is None:
        return None
    total = (mins + delta_minutes) % 1440
    return f"{total // 60:02d}:{total % 60:02d}"


def _read_cache(cache_key: str) -> dict[str, Any] | None:
    """Read a non-expired payload from TrainCacheTable."""
    if not os.environ.get("TRAIN_CACHE_TABLE", "").strip():
        return None

    try:
        table = get_table("TRAIN_CACHE_TABLE")
        response = table.get_item(Key={"train_key": cache_key})
    except (BotoCoreError, ClientError) as exc:
        logger.warning("Failed reading TrainCacheTable for %s: %s", cache_key, exc)
        return None

    item = response.get("Item")
    if not item:
        return None

    if int(item.get("ttl", 0)) <= int(time.time()):
        return None

    payload = item.get("payload")
    if not isinstance(payload, dict):
        return None

    return from_dynamodb(payload)


def _write_cache(cache_key: str, payload: dict[str, Any], ttl_seconds: int) -> None:
    """Persist a record in TrainCacheTable with the requested TTL."""
    if not os.environ.get("TRAIN_CACHE_TABLE", "").strip():
        return

    ttl = int(time.time()) + ttl_seconds
    try:
        table = get_table("TRAIN_CACHE_TABLE")
        table.put_item(
            Item={
                "train_key": cache_key,
                "ttl": ttl,
                "payload": payload,
                "updated_at": utc_now_iso(),
            }
        )
    except (BotoCoreError, ClientError) as exc:
        logger.warning("Failed writing TrainCacheTable for %s: %s", cache_key, exc)


def _normalize_schedule_payload(train_number: str, raw: dict[str, Any]) -> dict[str, Any] | None:
    """Normalize RailCore /trains/{train}/schedule JSON into {train_number, train_name, running_days, stops}."""
    data = raw.get("data") if isinstance(raw.get("data"), dict) else raw
    train_name = (
        data.get("train_name")
        or data.get("name")
        or data.get("trainName")
        or raw.get("train_name")
    )
    running_days = normalize_running_days(
        data.get("running_days") or data.get("run_days") or data.get("days")
    )
    raw_stops = (
        data.get("stops")
        or data.get("route")
        or data.get("schedule")
        or data.get("stations")
    )
    if not isinstance(raw_stops, list) or not raw_stops:
        return None

    stops: list[dict[str, Any]] = []
    running_offset = 0
    prev_clock: int | None = None
    origin_dep_clock: int | None = None

    for idx, stop in enumerate(raw_stops):
        if not isinstance(stop, dict):
            continue
        code = (
            stop.get("station_code")
            or stop.get("code")
            or stop.get("stationCode")
            or ""
        )
        clean_code = str(code).strip().upper()
        if not clean_code:
            continue
        name = (
            stop.get("station_name")
            or stop.get("name")
            or stop.get("stationName")
            or clean_code
        )
        arr = str(stop.get("arrival_time") or stop.get("arrival") or stop.get("sta") or "").strip()
        dep = str(stop.get("departure_time") or stop.get("departure") or stop.get("std") or arr).strip()
        if not arr:
            arr = dep

        explicit_offset = stop.get("offset_minutes")
        explicit_day = stop.get("day") or stop.get("day_number") or stop.get("day_of_journey")
        arr_clock = _parse_hhmm_to_minutes(arr)
        dep_clock = _parse_hhmm_to_minutes(dep)

        if idx == 0:
            origin_dep_clock = dep_clock if dep_clock is not None else arr_clock

        if explicit_offset is not None:
            offset = int(explicit_offset)
        elif explicit_day is not None and arr_clock is not None and origin_dep_clock is not None:
            offset = max(0, (int(explicit_day) - 1) * 1440 + arr_clock - origin_dep_clock)
        else:
            ref_clock = arr_clock if arr_clock is not None else dep_clock
            if prev_clock is not None and ref_clock is not None:
                delta = ref_clock - prev_clock
                if delta < 0:
                    delta += 1440
                running_offset += delta
            offset = running_offset
            # Advance prev_clock to departure for the next leg calculation.
            if dep_clock is not None:
                if arr_clock is not None and dep_clock != arr_clock:
                    halt_delta = dep_clock - arr_clock
                    if halt_delta < 0:
                        halt_delta += 1440
                    running_offset += halt_delta
                prev_clock = dep_clock
            elif ref_clock is not None:
                prev_clock = ref_clock

        if explicit_day is not None:
            stop_day = max(1, int(explicit_day))
        elif origin_dep_clock is not None:
            stop_day = ((origin_dep_clock + offset) // 1440) + 1
        else:
            stop_day = (offset // 1440) + 1

        stops.append(
            {
                "stop_index": len(stops),
                "code": clean_code,
                "name": str(name).strip(),
                "day": stop_day,
                "arrival_time": arr,
                "departure_time": dep,
                "offset_minutes": int(offset),
                "valid_boarding_days": shift_weekdays(running_days, stop_day - 1),
            }
        )

    if not stops:
        return None

    raw_total_duration = data.get("total_duration_minutes") or data.get("duration_minutes")
    try:
        total_duration = int(raw_total_duration) if raw_total_duration is not None else stops[-1]["offset_minutes"]
    except (TypeError, ValueError):
        total_duration = stops[-1]["offset_minutes"]

    return {
        "train_number": str(data.get("train_number") or train_number).strip(),
        "train_name": str(train_name or f"Train {train_number}").strip(),
        "running_days": running_days,
        "total_duration_minutes": total_duration,
        "stops": stops,
        "source": "live",
    }


def get_train_schedule(train_number: str) -> dict[str, Any] | None:
    """Fetch official train name and ordered stops from RailCore (with cache + catalog fallback)."""
    clean_train = str(train_number).strip()
    if not clean_train:
        return None

    cache_key = f"schedule#{clean_train}"
    cached = _read_cache(cache_key)
    if cached is not None:
        return cached

    api_key = os.environ.get("RAILCORE_API_KEY", "").strip()
    if api_key:
        base_url = os.environ.get("RAILCORE_BASE_URL", DEFAULT_RAILCORE_BASE_URL).rstrip("/")
        url = f"{base_url}/trains/{clean_train}/schedule"
        try:
            response = requests.get(
                url,
                headers=_railcore_headers(api_key),
                timeout=REQUEST_TIMEOUT_SECONDS,
            )
            if response.status_code == 404:
                return None
            if response.ok:
                raw_json = response.json()
                if isinstance(raw_json, dict):
                    normalized = _normalize_schedule_payload(clean_train, raw_json)
                    if normalized is not None:
                        _write_cache(cache_key, normalized, SCHEDULE_CACHE_TTL_SECONDS)
                        return normalized
            else:
                logger.warning(
                    "RailCore schedule HTTP %s for %s",
                    response.status_code,
                    clean_train,
                )
        except (requests.RequestException, ValueError) as exc:
            logger.warning("RailCore schedule request failed for %s: %s", clean_train, exc)

    fallback = train_catalog.lookup_train(clean_train)
    if fallback is not None:
        _write_cache(cache_key, fallback, SCHEDULE_CACHE_TTL_SECONDS)
    return fallback


def _normalize_between_payload(
    from_code: str,
    to_code: str,
    raw: dict[str, Any],
) -> list[dict[str, Any]]:
    """Normalize RailCore /routes/trains JSON into candidate train records."""
    data = raw.get("data") if isinstance(raw.get("data"), (dict, list)) else raw
    raw_trains = (
        data
        if isinstance(data, list)
        else (data.get("trains") or data.get("routes") or data.get("results") or [])
    )
    if not isinstance(raw_trains, list):
        return []

    results: list[dict[str, Any]] = []
    for entry in raw_trains:
        if not isinstance(entry, dict):
            continue
        t_num = str(
            entry.get("train_number") or entry.get("trainNumber") or entry.get("number") or ""
        ).strip()
        if not t_num:
            continue
        t_name = str(
            entry.get("extended_train_name")
            or entry.get("train_name")
            or entry.get("trainName")
            or entry.get("name")
            or f"Train {t_num}"
        ).strip()
        dep_time = str(
            entry.get("departure_time") or entry.get("from_std") or entry.get("std") or ""
        ).strip()
        arr_time = str(
            entry.get("arrival_time") or entry.get("to_sta") or entry.get("sta") or ""
        ).strip()

        raw_dur = entry.get("duration_minutes") or entry.get("travel_time_minutes")
        if raw_dur is not None:
            try:
                duration = max(30, int(raw_dur))
            except (TypeError, ValueError):
                duration = 360
        else:
            dep_min = _parse_hhmm_to_minutes(dep_time)
            arr_min = _parse_hhmm_to_minutes(arr_time)
            if dep_min is not None and arr_min is not None:
                duration = arr_min - dep_min
                if duration <= 0:
                    duration += 24 * 60
            else:
                duration = 360

        raw_stops_count = (
            entry.get("stops_count")
            or entry.get("halts")
            or entry.get("intermediate_stops")
            or 0
        )
        try:
            stops_count = int(raw_stops_count)
        except (TypeError, ValueError):
            stops_count = 0

        results.append(
            {
                "train_number": t_num,
                "train_name": t_name,
                "from_station": from_code,
                "to_station": to_code,
                "departure_time": dep_time,
                "arrival_time": arr_time,
                "scheduled_duration_minutes": duration,
                "stops_count": stops_count,
                "via_hub": None,
                "mode": "DIRECT_RAIL",
                "source": "live",
            }
        )
    return results


def get_trains_between(
    from_code: str,
    to_code: str,
    journey_date: str,
) -> list[dict[str, Any]]:
    """Fetch real trains running between from_code and to_code on journey_date."""
    clean_from = str(from_code).strip().upper()
    clean_to = str(to_code).strip().upper()
    clean_date = str(journey_date).strip()
    if not clean_from or not clean_to or clean_from == clean_to:
        return []

    cache_key = f"between#{clean_from}#{clean_to}#{clean_date}"
    cached = _read_cache(cache_key)
    if cached is not None and isinstance(cached.get("trains"), list):
        return cached["trains"]

    api_key = os.environ.get("RAILCORE_API_KEY", "").strip()
    if api_key:
        base_url = os.environ.get("RAILCORE_BASE_URL", DEFAULT_RAILCORE_BASE_URL).rstrip("/")
        url = f"{base_url}/routes/trains"
        try:
            response = requests.get(
                url,
                params={"from": clean_from, "to": clean_to, "date": clean_date},
                headers=_railcore_headers(api_key),
                timeout=REQUEST_TIMEOUT_SECONDS,
            )
            if response.ok:
                raw_json = response.json()
                if isinstance(raw_json, dict):
                    trains = _normalize_between_payload(clean_from, clean_to, raw_json)
                    _write_cache(cache_key, {"trains": trains}, LIVE_CACHE_TTL_SECONDS)
                    return trains
            else:
                logger.warning(
                    "RailCore routes/trains HTTP %s for %s->%s",
                    response.status_code,
                    clean_from,
                    clean_to,
                )
        except (requests.RequestException, ValueError) as exc:
            logger.warning(
                "RailCore routes/trains failed for %s->%s: %s",
                clean_from,
                clean_to,
                exc,
            )

    catalog_matches = train_catalog.find_trains_between(clean_from, clean_to)
    _write_cache(cache_key, {"trains": catalog_matches}, LIVE_CACHE_TTL_SECONDS)
    return catalog_matches


def _build_unavailable_status(train_number: str, date: str, reason: str) -> dict[str, Any]:
    """Return an explicit unavailable marker when live running status cannot be confirmed."""
    return {
        "train_number": train_number,
        "date": date,
        "status": "UNAVAILABLE",
        "delay_minutes": 0,
        "cancelled": False,
        "short_terminated": False,
        "diverted": False,
        "unavailable": True,
        "current_station": "Unavailable",
        "message": reason,
        "source": "unavailable",
        "fetched_at": utc_now_iso(),
    }


def _normalize_live_payload(
    train_number: str,
    date: str,
    raw: dict[str, Any],
) -> dict[str, Any]:
    data = raw.get("data") if isinstance(raw.get("data"), dict) else raw

    raw_delay = (
        data.get("delay_minutes")
        if data.get("delay_minutes") is not None
        else data.get("delay", data.get("late_minutes", 0))
    )
    try:
        delay_minutes = max(0, int(raw_delay))
    except (TypeError, ValueError):
        delay_minutes = 0

    cancellation_obj = (
        data.get("cancellation") if isinstance(data.get("cancellation"), dict) else {}
    )
    cancel_status = str(cancellation_obj.get("status") or "").strip().upper()
    raw_status = str(data.get("status") or "").strip().upper()

    short_terminated = bool(
        data.get("short_terminated")
        or data.get("is_short_terminated")
        or cancellation_obj.get("short_terminated")
        or cancellation_obj.get("partially_cancelled")
        or cancel_status in {"SHORT_TERMINATED", "PARTIALLY_CANCELLED"}
        or "SHORT_TERMINAT" in raw_status
    )

    cancelled = bool(
        data.get("cancelled")
        or data.get("is_cancelled")
        or cancellation_obj.get("fully_cancelled")
        or (cancel_status and cancel_status not in {"NOT_CANCELLED", "NONE"})
        or raw_status == "CANCELLED"
    )

    diverted = bool(
        data.get("diverted")
        or data.get("is_diverted")
        or raw_status == "DIVERTED"
    )

    current_station = (
        data.get("current_station")
        or data.get("current_station_name")
        or data.get("current_station_code")
        or data.get("station_name")
        or data.get("last_station")
        or "In Transit"
    )
    message = (
        data.get("status_text")
        or data.get("message")
        or data.get("status_note")
        or "Live status retrieved"
    )

    normalized_status = (
        "CANCELLED"
        if cancelled
        else ("SHORT_TERMINATED" if short_terminated else derive_status(delay_minutes))
    )

    station_timings: dict[str, dict[str, Any]] = {}
    raw_stations = data.get("stations") or data.get("route") or data.get("stops") or []
    if isinstance(raw_stations, list):
        for st in raw_stations:
            if not isinstance(st, dict):
                continue
            if st.get("is_stop") is False or st.get("is_stopping") is False:
                continue
            s_code = str(st.get("station_code") or st.get("code") or "").strip().upper()
            if not s_code:
                continue
            station_timings[s_code] = {
                "eta": st.get("eta"),
                "etd": st.get("etd"),
                "scheduled_arrival": st.get("scheduled_arrival"),
                "scheduled_departure": st.get("scheduled_departure"),
                "delay_arrival_minutes": st.get("delay_arrival_minutes"),
                "delay_departure_minutes": st.get("delay_departure_minutes"),
                "timing_basis": st.get("timing_basis"),
            }

    next_stop = data.get("next_stop")
    if isinstance(next_stop, dict):
        ns_code = str(next_stop.get("station_code") or next_stop.get("code") or "").strip().upper()
        if ns_code and ns_code not in station_timings:
            station_timings[ns_code] = {
                "eta": next_stop.get("eta"),
                "etd": next_stop.get("etd"),
                "scheduled_arrival": next_stop.get("scheduled_arrival"),
                "scheduled_departure": next_stop.get("scheduled_departure"),
                "delay_arrival_minutes": next_stop.get("delay_arrival_minutes"),
                "delay_departure_minutes": next_stop.get("delay_departure_minutes"),
                "timing_basis": next_stop.get("timing_basis"),
            }

    return {
        "train_number": train_number,
        "date": date,
        "status": normalized_status,
        "delay_minutes": delay_minutes,
        "current_delay_minutes": delay_minutes,
        "cancelled": cancelled,
        "short_terminated": short_terminated,
        "diverted": diverted,
        "unavailable": False,
        "current_station": str(current_station),
        "message": str(message),
        "station_timings": station_timings,
        "source": "live",
        "fetched_at": utc_now_iso(),
    }


def compute_boarding_metrics(
    train_number: str,
    from_station: str,
    live_status: dict[str, Any] | None = None,
    fallback_delay: int = 0,
) -> dict[str, Any]:
    """Compute current_delay_minutes, boarding_delay_minutes, and estimated_boarding_time."""
    clean_from = str(from_station).strip().upper()
    schedule = get_train_schedule(train_number)
    sched_dep: str | None = None
    if schedule:
        from_stop = next(
            (s for s in (schedule.get("stops") or []) if str(s.get("code", "")).upper() == clean_from),
            None,
        )
        if from_stop:
            sched_dep = _extract_hhmm(
                str(from_stop.get("departure_time") or from_stop.get("arrival_time") or "")
            )

    if live_status and not live_status.get("unavailable"):
        current_delay = max(
            0,
            int(
                live_status.get("current_delay_minutes")
                if live_status.get("current_delay_minutes") is not None
                else live_status.get("delay_minutes", fallback_delay)
            ),
        )
    else:
        current_delay = max(0, int(fallback_delay or 0))

    station_timings = (live_status or {}).get("station_timings") or {}
    stop_live = station_timings.get(clean_from) if isinstance(station_timings, dict) else None

    if isinstance(stop_live, dict):
        raw_stop_delay = (
            stop_live.get("delay_departure_minutes")
            if stop_live.get("delay_departure_minutes") is not None
            else stop_live.get("delay_arrival_minutes")
        )
        if raw_stop_delay is not None:
            try:
                boarding_delay = max(0, int(raw_stop_delay))
            except (TypeError, ValueError):
                boarding_delay = current_delay
        else:
            boarding_delay = current_delay

        basis_flag = str(stop_live.get("timing_basis") or "").strip().lower()
        boarding_estimated = basis_flag != "actual"
        est_time = (
            _extract_hhmm(stop_live.get("etd") or stop_live.get("eta"))
            or _add_minutes_hhmm(sched_dep, boarding_delay)
        )
    else:
        boarding_delay = current_delay
        boarding_estimated = True
        est_time = _add_minutes_hhmm(sched_dep, boarding_delay)

    return {
        "current_delay_minutes": current_delay,
        "boarding_delay_minutes": boarding_delay,
        "boarding_delay_estimated": boarding_estimated,
        "estimated_boarding_time": est_time,
    }


def get_live_status(train_number: str, date: str) -> dict[str, Any]:
    """Fetch live train status from RailCore with 5-minute DynamoDB caching."""
    clean_train = str(train_number).strip()
    clean_date = str(date).strip()
    train_key = f"{clean_train}#{clean_date}"

    cached = _read_cache(train_key)
    if cached is not None and not cached.get("unavailable"):
        cached["source"] = "cache"
        return cached

    api_key = os.environ.get("RAILCORE_API_KEY", "").strip()
    if not api_key:
        return _build_unavailable_status(
            clean_train,
            clean_date,
            "RAILCORE_API_KEY not configured",
        )

    base_url = os.environ.get("RAILCORE_BASE_URL", DEFAULT_RAILCORE_BASE_URL).rstrip("/")
    url = f"{base_url}/trains/{clean_train}/live"

    try:
        response = requests.get(
            url,
            params={"date": clean_date},
            headers=_railcore_headers(api_key),
            timeout=REQUEST_TIMEOUT_SECONDS,
        )
        if response.status_code == 429:
            logger.warning("RailCore API rate-limited for %s", train_key)
            return _build_unavailable_status(
                clean_train,
                clean_date,
                "Live status unavailable (rate limit reached)",
            )
        if not response.ok:
            logger.warning("RailCore API HTTP %s for %s", response.status_code, train_key)
            return _build_unavailable_status(
                clean_train,
                clean_date,
                f"Live status unavailable (HTTP {response.status_code})",
            )

        raw_json = response.json()
        if not isinstance(raw_json, dict):
            raise ValueError("Expected JSON object from RailCore API")
        status_payload = _normalize_live_payload(clean_train, clean_date, raw_json)
    except (requests.RequestException, ValueError) as exc:
        logger.warning("RailCore API call failed for %s: %s", train_key, exc)
        return _build_unavailable_status(
            clean_train,
            clean_date,
            "Live status request failed",
        )

    _write_cache(train_key, status_payload, LIVE_CACHE_TTL_SECONDS)
    return status_payload


# Backwards-compatible alias
fetch_live_status = get_live_status
