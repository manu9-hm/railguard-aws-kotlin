"""Real-data disruption alternative finder and ETA ranker for RailGuard."""

from datetime import datetime, timedelta, timezone
from typing import Any

try:
    from . import railcore_client
except ImportError:
    import railcore_client

_IST_OFFSET = timezone(timedelta(hours=5, minutes=30))
_TRANSFER_HUBS = ("NGP", "BPL", "BZA", "ET", "BPQ", "KPD", "PRYJ")
_MAX_CANDIDATES_TO_CHECK = 5
_CONNECTION_BUFFER_MINUTES = 20


def _parse_hhmm(hhmm: str) -> int | None:
    raw = str(hhmm).strip()
    if "T" in raw:
        raw = raw.split("T", 1)[1]
    parts = raw.split(":")
    if len(parts) < 2:
        return None
    try:
        return int(parts[0]) * 60 + int(parts[1][:2])
    except ValueError:
        return None


def _current_ist_minutes() -> tuple[str, int]:
    now_ist = datetime.now(_IST_OFFSET)
    return now_ist.date().isoformat(), now_ist.hour * 60 + now_ist.minute


def _get_segment_schedule_info(
    train_number: str,
    from_station: str,
    to_station: str,
    journey_date: str,
) -> tuple[int | None, int | None]:
    """Return (dep_minutes_of_day, segment_duration_minutes) from real RailCore data."""
    between = railcore_client.get_trains_between(from_station, to_station, journey_date)
    match = next(
        (t for t in between if str(t.get("train_number", "")).strip() == train_number),
        None,
    )
    if match:
        dep_min = _parse_hhmm(str(match.get("departure_time") or ""))
        dur = match.get("scheduled_duration_minutes")
        if dep_min is not None and dur is not None:
            return dep_min, int(dur)

    schedule = railcore_client.get_train_schedule(train_number)
    if not schedule:
        return None, None
    stops = schedule.get("stops") or []
    from_stop = next((s for s in stops if s.get("code") == from_station), None)
    to_stop = next((s for s in stops if s.get("code") == to_station), None)
    if not from_stop or not to_stop:
        return None, None

    dep_min = _parse_hhmm(str(from_stop.get("departure_time") or ""))
    from_off = int(from_stop.get("offset_minutes", 0) or 0)
    to_off = int(to_stop.get("offset_minutes", 0) or 0)
    duration = max(30, to_off - from_off) if to_off > from_off else None
    return dep_min, duration


def compute_previous_leg_earliest_boarding(
    prev_leg: dict[str, Any],
    today_ist: str,
    transfer_buffer_minutes: int = _CONNECTION_BUFFER_MINUTES,
) -> tuple[str, int, str]:
    """Compute (earliest_date, earliest_minutes_of_day, 'HH:MM') after prev_leg finishes."""
    prev_date = str(prev_leg.get("journey_date", "")).strip() or today_ist
    prev_from = str(prev_leg.get("from_station", "")).strip().upper()
    prev_to = str(prev_leg.get("to_station", "")).strip().upper()
    prev_train = str(prev_leg.get("train_number", "")).strip()

    selected = prev_leg.get("selected_route")
    if prev_leg.get("status") == "REROUTED" and isinstance(selected, dict):
        dep_wait = int(selected.get("departure_in_minutes", 0) or 0)
        dur = int(selected.get("estimated_duration_minutes", 360) or 360)
        base_min = _current_ist_minutes()[1] if prev_date == today_ist else 0
        total_min = base_min + dep_wait + dur + transfer_buffer_minutes
    else:
        dep_min, dur = _get_segment_schedule_info(prev_train, prev_from, prev_to, prev_date)
        if dep_min is None:
            dep_min = 0
        if dur is None:
            dur = 360

        delay = int(prev_leg.get("delay_minutes", 0) or 0)
        if prev_date == today_ist and not prev_leg.get("simulated"):
            live = railcore_client.get_live_status(prev_train, prev_date)
            if not live.get("unavailable"):
                station_timings = live.get("station_timings") or {}
                dest_stop = station_timings.get(prev_to) if isinstance(station_timings, dict) else None
                if isinstance(dest_stop, dict) and dest_stop.get("delay_arrival_minutes") is not None:
                    delay = max(0, int(dest_stop["delay_arrival_minutes"]))
                else:
                    delay = max(0, int(live.get("delay_minutes", delay) or 0))

        total_min = dep_min + dur + delay + transfer_buffer_minutes

    day_shift = total_min // 1440
    clock_min = total_min % 1440
    base_dt = datetime.strptime(prev_date, "%Y-%m-%d").date()
    earliest_date = (base_dt + timedelta(days=day_shift)).isoformat()
    earliest_hhmm = f"{clock_min // 60:02d}:{clock_min % 60:02d}"
    return earliest_date, clock_min, earliest_hhmm


def _compute_departure_wait_minutes(
    candidate_dep_time: str,
    reference_minutes: int | None,
    *,
    strict_same_day: bool,
) -> int | None:
    """Return minutes until candidate departure, or None if before reference_minutes."""
    cand_min = _parse_hhmm(candidate_dep_time)
    if cand_min is None or reference_minutes is None:
        return None

    diff = cand_min - reference_minutes
    if not strict_same_day and diff < -720:
        diff += 24 * 60
    if diff < 0:
        return None
    return diff


def _is_disqualified_live_status(live: dict[str, Any]) -> bool:
    """Return True if live status is unavailable, cancelled, or short-terminated."""
    return bool(
        live.get("unavailable")
        or live.get("cancelled")
        or live.get("short_terminated")
        or live.get("status") in {"UNAVAILABLE", "CANCELLED", "SHORT_TERMINATED"}
    )


def generate_disruption_reason(
    from_station: str,
    to_station: str,
    delay_minutes: int,
    train_number: str = "",
    has_connecting_legs: bool = False,
) -> str:
    """Build a clear disruption reason for delayed legs."""
    orig = str(from_station).strip().upper()
    dest = str(to_station).strip().upper()
    train_label = f"Train {train_number} " if train_number else ""
    if has_connecting_legs:
        return (
            f"{train_label}({orig} -> {dest}) is +{delay_minutes}m delayed. "
            "Evaluating upcoming real trains to protect your next connection."
        )
    return f"{train_label}({orig} -> {dest}) is currently +{delay_minutes}m delayed."


def _evaluate_direct_candidates(
    from_station: str,
    to_station: str,
    journey_date: str,
    delay_minutes: int,
    current_train_number: str,
    original_remaining_eta: int,
    reference_minutes: int | None,
    strict_same_day: bool,
    require_faster: bool,
) -> list[dict[str, Any]]:
    """Fetch real direct trains via railcore_client and rank against live ETA."""
    raw_candidates = railcore_client.get_trains_between(
        from_station,
        to_station,
        journey_date,
    )
    eligible: list[tuple[dict[str, Any], int]] = []
    for cand in raw_candidates:
        t_num = str(cand.get("train_number", "")).strip()
        if not t_num or t_num == current_train_number:
            continue
        dep_wait = _compute_departure_wait_minutes(
            str(cand.get("departure_time") or ""),
            reference_minutes,
            strict_same_day=strict_same_day,
        )
        if dep_wait is None:
            continue
        eligible.append((cand, dep_wait))

    eligible.sort(
        key=lambda pair: pair[1] + int(pair[0].get("scheduled_duration_minutes", 360))
    )

    evaluated: list[dict[str, Any]] = []

    for cand, dep_wait in eligible[:_MAX_CANDIDATES_TO_CHECK]:
        t_num = str(cand["train_number"]).strip()
        live = railcore_client.get_live_status(t_num, journey_date)
        if _is_disqualified_live_status(live):
            continue

        cand_delay = int(live.get("delay_minutes", 0) or 0)
        cand_duration = int(cand.get("scheduled_duration_minutes", 360) or 360)
        cand_live_eta = dep_wait + cand_duration + cand_delay
        time_saved = original_remaining_eta - cand_live_eta
        if require_faster and time_saved <= 0:
            continue

        confidence = max(55, min(98, 95 - (cand_delay // 2)))
        dep_str = str(cand.get("departure_time") or "").strip() or f"in {dep_wait}m"
        arr_str = str(cand.get("arrival_time") or "").strip()
        arr_note = f", arrives {arr_str}" if arr_str else ""
        if time_saved > 0:
            eta_note = f"arriving {time_saved} min earlier than Train {current_train_number} (+{delay_minutes}m)"
        else:
            eta_note = f"arriving {abs(time_saved)} min after Train {current_train_number} schedule"

        basis = (
            f"Train {t_num} ({cand['train_name']}) departs {dep_str} "
            f"(live delay +{cand_delay}m{arr_note}), {eta_note}."
        )

        evaluated.append(
            {
                "route_id": f"{from_station.lower()}-{to_station.lower()}-{t_num}",
                "service_name": cand["train_name"],
                "train_number": t_num,
                "from_station": from_station,
                "to_station": to_station,
                "via_hub": None,
                "mode": "DIRECT_RAIL",
                "departure_in_minutes": dep_wait,
                "estimated_duration_minutes": cand_duration,
                "estimated_time_saved_minutes": max(0, time_saved),
                "stops_count": int(cand.get("stops_count", 0) or 0),
                "confidence_score": confidence,
                "live_eta_minutes": cand_live_eta,
                "basis": basis,
                "reason": basis,
            }
        )

    return evaluated


def _evaluate_transfer_candidates(
    from_station: str,
    to_station: str,
    journey_date: str,
    delay_minutes: int,
    current_train_number: str,
    original_remaining_eta: int,
    reference_minutes: int | None,
    strict_same_day: bool,
    require_faster: bool,
) -> list[dict[str, Any]]:
    """Find real 2-leg hub transfer options using verified trains from get_trains_between."""
    evaluated: list[dict[str, Any]] = []

    for hub in _TRANSFER_HUBS:
        if hub in {from_station, to_station}:
            continue
        leg1_list = railcore_client.get_trains_between(from_station, hub, journey_date)
        leg2_list = railcore_client.get_trains_between(hub, to_station, journey_date)
        if not leg1_list or not leg2_list:
            continue

        leg1 = next(
            (
                c
                for c in leg1_list
                if str(c.get("train_number", "")).strip() != current_train_number
                and _compute_departure_wait_minutes(
                    str(c.get("departure_time") or ""),
                    reference_minutes,
                    strict_same_day=strict_same_day,
                )
                is not None
            ),
            None,
        )
        if not leg1:
            continue

        dep_wait = _compute_departure_wait_minutes(
            str(leg1.get("departure_time") or ""),
            reference_minutes,
            strict_same_day=strict_same_day,
        )
        if dep_wait is None:
            continue

        t1 = str(leg1["train_number"]).strip()
        leg1_dur = int(leg1.get("scheduled_duration_minutes", 240))
        hub_arrival_clock = (
            (reference_minutes + dep_wait + leg1_dur) % 1440
            if reference_minutes is not None
            else None
        )

        leg2 = None
        leg2_wait = 35
        for c2 in leg2_list:
            t2_cand = str(c2.get("train_number", "")).strip()
            if not t2_cand or t2_cand in {current_train_number, t1}:
                continue
            c2_dep = _parse_hhmm(str(c2.get("departure_time") or ""))
            if c2_dep is not None and hub_arrival_clock is not None:
                wait_at_hub = c2_dep - hub_arrival_clock
                if wait_at_hub < 0:
                    wait_at_hub += 1440
                if wait_at_hub < 30 or wait_at_hub > 360:
                    continue
                leg2 = c2
                leg2_wait = wait_at_hub
                break
            elif hub_arrival_clock is None:
                leg2 = c2
                break

        if not leg2:
            continue

        t2 = str(leg2["train_number"]).strip()
        live1 = railcore_client.get_live_status(t1, journey_date)
        live2 = railcore_client.get_live_status(t2, journey_date)
        if _is_disqualified_live_status(live1) or _is_disqualified_live_status(live2):
            continue

        delay1 = int(live1.get("delay_minutes", 0) or 0)
        delay2 = int(live2.get("delay_minutes", 0) or 0)
        total_duration = leg1_dur + leg2_wait + int(leg2.get("scheduled_duration_minutes", 240))
        cand_live_eta = dep_wait + total_duration + delay1 + delay2
        time_saved = original_remaining_eta - cand_live_eta
        if require_faster and time_saved <= 0:
            continue

        confidence = max(50, min(92, 86 - ((delay1 + delay2) // 2)))
        eta_phrase = (
            f"saves {time_saved} min vs Train {current_train_number} (+{delay_minutes}m)"
            if time_saved > 0
            else f"arrives {abs(time_saved)} min after scheduled leg"
        )
        basis = (
            f"Transfer via {hub}: Train {t1} (dep {leg1.get('departure_time')}, +{delay1}m) + "
            f"Train {t2} (+{delay2}m, {leg2_wait}m layover), {eta_phrase}."
        )

        evaluated.append(
            {
                "route_id": f"{from_station.lower()}-{hub.lower()}-{to_station.lower()}-{t1}-{t2}",
                "service_name": f"{leg1['train_name']} + {leg2['train_name']}",
                "train_number": f"{t1} / {t2}",
                "from_station": from_station,
                "to_station": to_station,
                "via_hub": hub,
                "mode": "TRANSFER_RAIL",
                "departure_in_minutes": dep_wait,
                "estimated_duration_minutes": total_duration,
                "estimated_time_saved_minutes": max(0, time_saved),
                "stops_count": int(leg1.get("stops_count", 0)) + int(leg2.get("stops_count", 0)),
                "confidence_score": confidence,
                "live_eta_minutes": cand_live_eta,
                "basis": basis,
                "reason": basis,
            }
        )

    return evaluated


def find_alternative_routes(
    from_station: str,
    to_station: str,
    delay_minutes: int,
    current_train_number: str = "",
    journey_date: str = "",
    prioritize_connection: bool = False,
    earliest_boarding_minutes: int | None = None,
    require_faster: bool = True,
    empty_message_override: str | None = None,
) -> tuple[list[dict[str, Any]], str | None]:
    """Find and rank real upcoming alternative trains using live schedules and running status."""
    orig = str(from_station).strip().upper()
    dest = str(to_station).strip().upper()
    clean_train = str(current_train_number).strip()
    clean_date = str(journey_date).strip()

    today_ist, now_ist_min = _current_ist_minutes()
    if clean_date and clean_date < today_ist:
        return [], empty_message_override or "No faster upcoming real trains available today on this route."

    is_today = not clean_date or clean_date == today_ist
    orig_dep_min, orig_duration = _get_segment_schedule_info(
        clean_train,
        orig,
        dest,
        clean_date or today_ist,
    )
    if orig_duration is None:
        orig_duration = 540

    if earliest_boarding_minutes is not None:
        reference_minutes = (
            max(now_ist_min, earliest_boarding_minutes) if is_today else earliest_boarding_minutes
        )
        strict_same_day = True
    elif is_today:
        reference_minutes = now_ist_min
        strict_same_day = True
    else:
        reference_minutes = orig_dep_min if orig_dep_min is not None else 0
        strict_same_day = True

    if orig_dep_min is not None:
        original_remaining_eta = (orig_dep_min + orig_duration + delay_minutes) - reference_minutes
    else:
        original_remaining_eta = orig_duration + delay_minutes

    if require_faster and original_remaining_eta <= 0:
        return [], empty_message_override or "No faster upcoming real trains available today on this route."

    direct = _evaluate_direct_candidates(
        orig,
        dest,
        clean_date or today_ist,
        delay_minutes,
        clean_train,
        original_remaining_eta,
        reference_minutes,
        strict_same_day,
        require_faster,
    )
    transfers: list[dict[str, Any]] = []
    if prioritize_connection or len(direct) < 2:
        transfers = _evaluate_transfer_candidates(
            orig,
            dest,
            clean_date or today_ist,
            delay_minutes,
            clean_train,
            original_remaining_eta,
            reference_minutes,
            strict_same_day,
            require_faster,
        )

    combined = direct + transfers
    if not combined:
        return [], empty_message_override or "No faster upcoming real trains available today on this route."

    combined.sort(
        key=lambda r: (
            int(r["live_eta_minutes"]),
            0 if r["mode"] == "DIRECT_RAIL" else 1,
            -int(r["estimated_time_saved_minutes"]),
            -int(r["confidence_score"]),
        )
    )
    for route in combined:
        route.pop("live_eta_minutes", None)

    return combined[:5], None
