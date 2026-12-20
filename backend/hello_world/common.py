"""Shared utilities for RailGuard Lambda handlers and clients."""

from datetime import datetime, timedelta, timezone
from decimal import Decimal
import os
from typing import Any

import boto3

IST_OFFSET = timezone(timedelta(hours=5, minutes=30))
WEEKDAY_SHORT = ("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
WEEKDAY_FULL = (
    "Monday",
    "Tuesday",
    "Wednesday",
    "Thursday",
    "Friday",
    "Saturday",
    "Sunday",
)
_DAY_ALIASES: dict[str, int] = {
    "MON": 0,
    "MONDAY": 0,
    "TUE": 1,
    "TUES": 1,
    "TUESDAY": 1,
    "WED": 2,
    "WEDNESDAY": 2,
    "THU": 3,
    "THUR": 3,
    "THURS": 3,
    "THURSDAY": 3,
    "FRI": 4,
    "FRIDAY": 4,
    "SAT": 5,
    "SATURDAY": 5,
    "SUN": 6,
    "SUNDAY": 6,
}


def get_table(env_var: str):
    """Return a boto3 DynamoDB Table resource configured by an environment variable."""
    table_name = os.environ.get(env_var, "").strip()
    if not table_name:
        raise RuntimeError(f"Missing required environment variable: {env_var}")
    return boto3.resource("dynamodb").Table(table_name)


def utc_now_iso() -> str:
    """Return the current UTC timestamp in ISO-8601 format."""
    return datetime.now(timezone.utc).isoformat()


def today_ist_date() -> str:
    """Return today's date string (YYYY-MM-DD) in Indian Standard Time."""
    return datetime.now(IST_OFFSET).date().isoformat()


def normalize_running_days(raw_days: Any) -> list[str]:
    """Normalize weekday tokens (e.g., ['FRI'] or ['Monday']) to ['Fri'], ['Mon']."""
    if not isinstance(raw_days, (list, tuple)) or not raw_days:
        return list(WEEKDAY_SHORT)

    seen: set[int] = set()
    normalized: list[str] = []
    for item in raw_days:
        key = str(item).strip().upper()
        idx = _DAY_ALIASES.get(key)
        if idx is not None and idx not in seen:
            seen.add(idx)
            normalized.append(WEEKDAY_SHORT[idx])

    return normalized or list(WEEKDAY_SHORT)


def shift_weekdays(running_days: list[str], day_offset: int) -> list[str]:
    """Shift a train's origin running days by (stop_day - 1) days for boarding validation."""
    if day_offset <= 0:
        return list(running_days)

    shifted: list[str] = []
    seen: set[int] = set()
    for day in running_days:
        idx = _DAY_ALIASES.get(str(day).strip().upper())
        if idx is None:
            continue
        new_idx = (idx + day_offset) % 7
        if new_idx not in seen:
            seen.add(new_idx)
            shifted.append(WEEKDAY_SHORT[new_idx])
    return shifted


def date_weekday_index(journey_date: str) -> int:
    """Parse YYYY-MM-DD and return weekday index (0=Mon .. 6=Sun)."""
    parsed = datetime.strptime(str(journey_date).strip(), "%Y-%m-%d")
    return parsed.weekday()


def derive_status(delay_minutes: int) -> str:
    """Map a delay in minutes to the canonical RailGuard trip status."""
    if delay_minutes >= 60:
        return "CRITICAL"
    if delay_minutes > 0:
        return "DELAYED"
    return "ON_TIME"


def from_dynamodb(value: Any) -> Any:
    """Recursively convert DynamoDB Decimal values to int or float for JSON output."""
    if isinstance(value, Decimal):
        return int(value) if value % 1 == 0 else float(value)
    if isinstance(value, list):
        return [from_dynamodb(item) for item in value]
    if isinstance(value, dict):
        return {key: from_dynamodb(val) for key, val in value.items()}
    return value
