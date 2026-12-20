"""Verified Indian Railways train schedules for offline/fallback validation."""

from typing import Any

try:
    from .common import WEEKDAY_SHORT, shift_weekdays
except ImportError:
    from common import WEEKDAY_SHORT, shift_weekdays

# Each stop: (station_code, station_name, dep_offset_minutes, dep_time_hhmm, arr_time_hhmm)
_STATION_NAMES: dict[str, str] = {
    "AGC": "Agra Cantt",
    "AKP": "Anakapalle",
    "AMI": "Amravati",
    "ASN": "Asansol Jn",
    "BD": "Badnera Jn",
    "BPL": "Bhopal Jn",
    "BPQ": "Balharshah",
    "BRC": "Vadodara Jn",
    "BVI": "Borivali",
    "BZA": "Vijayawada Jn",
    "CNB": "Kanpur Central",
    "DDU": "Pt. DD Upadhyaya Jn",
    "DHN": "Dhanbad Jn",
    "DNR": "Danapur",
    "EE": "Eluru",
    "ET": "Itarsi Jn",
    "GAYA": "Gaya Jn",
    "GDR": "Gudur Jn",
    "GNT": "Guntur Jn",
    "HWH": "Howrah Jn",
    "HYB": "Hyderabad Deccan",
    "JBP": "Jabalpur",
    "KOTA": "Kota Jn",
    "KPD": "Katpadi Jn",
    "KTE": "Katni",
    "KZJ": "Kazipet Jn",
    "LPI": "Lingampalli",
    "MAS": "MGR Chennai Central",
    "MMCT": "Mumbai Central",
    "MYS": "Mysuru Jn",
    "NDLS": "New Delhi",
    "NGP": "Nagpur",
    "NLR": "Nellore",
    "NU": "Narsinghpur",
    "NZM": "Hazrat Nizamuddin",
    "OGL": "Ongole",
    "PPI": "Pipariya",
    "PRYJ": "Prayagraj Jn",
    "RJY": "Rajahmundry",
    "RTM": "Ratlam Jn",
    "SBC": "KSR Bengaluru",
    "SC": "Secunderabad Jn",
    "SLO": "Samalkot Jn",
    "ST": "Surat",
    "TDD": "Tadepalligudem",
    "TPTY": "Tirupati",
    "TUNI": "Tuni",
    "VAPI": "Vapi",
    "VGLJ": "V Lakshmibai Jhansi",
    "VSKP": "Visakhapatnam",
    "WL": "Warangal",
    "WR": "Wardha Jn",
}


def _stops(
    entries: list[tuple[str, int, str, str]],
    running_days: list[str] | None = None,
) -> list[dict[str, Any]]:
    days = running_days or list(WEEKDAY_SHORT)
    stops_list: list[dict[str, Any]] = []
    origin_clock_min: int | None = None
    for idx, (code, offset, arr, dep) in enumerate(entries):
        if idx == 0:
            parts = dep.split(":")
            origin_clock_min = int(parts[0]) * 60 + int(parts[1])
        clock_total = (origin_clock_min or 0) + offset
        stop_day = (clock_total // 1440) + 1
        stops_list.append(
            {
                "stop_index": idx,
                "code": code,
                "name": _STATION_NAMES.get(code, code),
                "day": stop_day,
                "offset_minutes": offset,
                "arrival_time": arr,
                "departure_time": dep,
                "valid_boarding_days": shift_weekdays(days, stop_day - 1),
            }
        )
    return stops_list


TRAIN_SCHEDULES: dict[str, dict[str, Any]] = {
    "12723": {
        "train_number": "12723",
        "train_name": "Telangana Express",
        "stops": _stops([
            ("HYB", 0, "06:25", "06:25"),
            ("SC", 20, "06:45", "06:50"),
            ("KZJ", 135, "08:35", "08:37"),
            ("BPQ", 345, "12:05", "12:10"),
            ("NGP", 525, "15:05", "15:10"),
            ("BPL", 865, "20:45", "20:55"),
            ("VGLJ", 1075, "00:15", "00:23"),
            ("AGC", 1235, "02:55", "02:57"),
            ("NDLS", 1425, "06:10", "06:10"),
        ]),
    },
    "12724": {
        "train_number": "12724",
        "train_name": "Telangana Express",
        "stops": _stops([
            ("NDLS", 0, "16:00", "16:00"),
            ("AGC", 155, "18:35", "18:37"),
            ("VGLJ", 325, "21:20", "21:28"),
            ("BPL", 545, "01:00", "01:05"),
            ("NGP", 895, "06:50", "06:55"),
            ("BPQ", 1080, "09:55", "10:00"),
            ("KZJ", 1290, "13:25", "13:27"),
            ("SC", 1410, "15:30", "15:35"),
            ("HYB", 1445, "16:05", "16:05"),
        ]),
    },
    "12721": {
        "train_number": "12721",
        "train_name": "Dakshin Express",
        "stops": _stops([
            ("HYB", 0, "23:00", "23:00"),
            ("SC", 20, "23:20", "23:25"),
            ("KZJ", 145, "01:20", "01:22"),
            ("BPQ", 375, "05:10", "05:15"),
            ("NGP", 565, "08:20", "08:25"),
            ("ET", 805, "12:20", "12:30"),
            ("BPL", 910, "14:05", "14:15"),
            ("VGLJ", 1150, "18:05", "18:13"),
            ("AGC", 1345, "21:20", "21:25"),
            ("NZM", 1545, "00:45", "00:45"),
        ]),
    },
    "12722": {
        "train_number": "12722",
        "train_name": "Dakshin Express",
        "stops": _stops([
            ("NZM", 0, "22:50", "22:50"),
            ("AGC", 175, "01:40", "01:45"),
            ("VGLJ", 375, "05:00", "05:08"),
            ("BPL", 625, "09:10", "09:15"),
            ("ET", 730, "11:00", "11:10"),
            ("NGP", 975, "15:05", "15:10"),
            ("BPQ", 1175, "18:25", "18:30"),
            ("KZJ", 1410, "22:18", "22:20"),
            ("SC", 1540, "00:30", "00:35"),
            ("HYB", 1575, "01:05", "01:05"),
        ]),
    },
    "12708": {
        "train_number": "12708",
        "train_name": "AP Sampark Kranti Express",
        "stops": _stops([
            ("TPTY", 0, "05:45", "05:45"),
            ("BZA", 365, "11:50", "12:00"),
            ("WL", 535, "14:40", "14:42"),
            ("BPQ", 755, "18:20", "18:25"),
            ("NGP", 940, "21:25", "21:30"),
            ("BPL", 1285, "03:05", "03:15"),
            ("VGLJ", 1500, "06:40", "06:48"),
            ("NZM", 1845, "12:30", "12:30"),
        ]),
    },
    "12621": {
        "train_number": "12621",
        "train_name": "Tamil Nadu Express",
        "stops": _stops([
            ("MAS", 0, "22:00", "22:00"),
            ("GDR", 115, "23:53", "23:55"),
            ("NLR", 145, "00:23", "00:25"),
            ("OGL", 230, "01:48", "01:50"),
            ("BZA", 370, "04:10", "04:20"),
            ("WL", 545, "07:03", "07:05"),
            ("BPQ", 760, "10:40", "10:45"),
            ("NGP", 940, "13:40", "13:45"),
            ("BPL", 1280, "19:15", "19:25"),
            ("VGLJ", 1495, "22:50", "22:58"),
            ("AGC", 1665, "01:40", "01:45"),
            ("NDLS", 1835, "04:35", "04:35"),
        ]),
    },
    "12622": {
        "train_number": "12622",
        "train_name": "Tamil Nadu Express",
        "stops": _stops([
            ("NDLS", 0, "21:05", "21:05"),
            ("AGC", 155, "23:38", "23:40"),
            ("VGLJ", 325, "02:25", "02:33"),
            ("BPL", 545, "06:05", "06:15"),
            ("NGP", 895, "11:55", "12:00"),
            ("BPQ", 1080, "15:00", "15:05"),
            ("WL", 1295, "18:38", "18:40"),
            ("BZA", 1480, "21:40", "21:50"),
            ("OGL", 1605, "23:48", "23:50"),
            ("NLR", 1695, "01:18", "01:20"),
            ("GDR", 1730, "01:53", "01:55"),
            ("MAS", 1865, "04:10", "04:10"),
        ]),
    },
    "12615": {
        "train_number": "12615",
        "train_name": "Grand Trunk Express",
        "stops": _stops([
            ("MAS", 0, "18:50", "18:50"),
            ("GDR", 115, "20:43", "20:45"),
            ("BZA", 385, "01:15", "01:25"),
            ("WL", 565, "04:13", "04:15"),
            ("BPQ", 790, "07:55", "08:00"),
            ("NGP", 980, "11:05", "11:10"),
            ("ET", 1225, "15:10", "15:20"),
            ("BPL", 1330, "16:55", "17:05"),
            ("VGLJ", 1565, "20:50", "20:58"),
            ("AGC", 1755, "00:05", "00:10"),
            ("NDLS", 1955, "03:25", "03:25"),
        ]),
    },
    "12616": {
        "train_number": "12616",
        "train_name": "Grand Trunk Express",
        "stops": _stops([
            ("NDLS", 0, "16:10", "16:10"),
            ("AGC", 170, "18:55", "19:00"),
            ("VGLJ", 355, "22:00", "22:08"),
            ("BPL", 595, "02:00", "02:10"),
            ("ET", 700, "03:45", "03:55"),
            ("NGP", 950, "07:55", "08:00"),
            ("BPQ", 1145, "11:10", "11:15"),
            ("WL", 1365, "14:53", "14:55"),
            ("BZA", 1560, "18:05", "18:15"),
            ("GDR", 1815, "22:23", "22:25"),
            ("MAS", 1955, "00:45", "00:45"),
        ]),
    },
    "12295": {
        "train_number": "12295",
        "train_name": "Sanghamitra Express",
        "stops": _stops([
            ("SBC", 0, "09:15", "09:15"),
            ("KPD", 195, "12:28", "12:30"),
            ("MAS", 315, "14:25", "14:40"),
            ("GDR", 435, "16:28", "16:30"),
            ("BZA", 705, "20:55", "21:05"),
            ("WL", 880, "23:53", "23:55"),
            ("BPQ", 1105, "03:35", "03:40"),
            ("NGP", 1295, "06:45", "06:50"),
            ("ET", 1545, "10:55", "11:05"),
            ("JBP", 1745, "14:15", "14:25"),
            ("KTE", 1815, "15:30", "15:35"),
            ("PRYJ", 2045, "19:15", "19:20"),
            ("DDU", 2185, "21:35", "21:45"),
            ("DNR", 2365, "00:40", "00:40"),
        ]),
    },
    "12296": {
        "train_number": "12296",
        "train_name": "Sanghamitra Express",
        "stops": _stops([
            ("DNR", 0, "20:15", "20:15"),
            ("DDU", 175, "23:05", "23:15"),
            ("PRYJ", 315, "01:25", "01:30"),
            ("KTE", 545, "05:15", "05:20"),
            ("JBP", 620, "06:30", "06:40"),
            ("ET", 830, "10:00", "10:10"),
            ("NGP", 1085, "14:15", "14:20"),
            ("BPQ", 1275, "17:25", "17:30"),
            ("WL", 1500, "21:13", "21:15"),
            ("BZA", 1685, "00:15", "00:25"),
            ("GDR", 1935, "04:28", "04:30"),
            ("MAS", 2065, "06:35", "06:50"),
            ("KPD", 2190, "08:43", "08:45"),
            ("SBC", 2395, "12:10", "12:10"),
        ]),
    },
    "12159": {
        "train_number": "12159",
        "train_name": "Amravati - Jabalpur SF Express",
        "stops": _stops([
            ("AMI", 0, "16:45", "16:45"),
            ("BD", 20, "17:02", "17:05"),
            ("WR", 100, "18:22", "18:25"),
            ("NGP", 175, "19:35", "19:45"),
            ("ET", 415, "23:35", "23:45"),
            ("PPI", 470, "00:32", "00:34"),
            ("NU", 535, "01:38", "01:40"),
            ("JBP", 615, "03:00", "03:00"),
        ]),
    },
    "12160": {
        "train_number": "12160",
        "train_name": "Jabalpur - Amravati SF Express",
        "stops": _stops([
            ("JBP", 0, "21:20", "21:20"),
            ("NU", 70, "22:28", "22:30"),
            ("PPI", 135, "23:32", "23:34"),
            ("ET", 195, "00:30", "00:40"),
            ("NGP", 445, "04:40", "04:50"),
            ("WR", 515, "05:53", "05:55"),
            ("BD", 600, "07:18", "07:20"),
            ("AMI", 625, "07:45", "07:45"),
        ]),
    },
    "12951": {
        "train_number": "12951",
        "train_name": "Mumbai Central - New Delhi Tejas Rajdhani",
        "stops": _stops([
            ("MMCT", 0, "17:00", "17:00"),
            ("ST", 160, "19:38", "19:43"),
            ("BRC", 250, "21:05", "21:15"),
            ("RTM", 420, "23:57", "00:00"),
            ("KOTA", 590, "02:45", "02:50"),
            ("NDLS", 930, "08:30", "08:30"),
        ]),
    },
    "12952": {
        "train_number": "12952",
        "train_name": "New Delhi - Mumbai Central Tejas Rajdhani",
        "stops": _stops([
            ("NDLS", 0, "16:55", "16:55"),
            ("KOTA", 295, "21:45", "21:50"),
            ("RTM", 470, "00:42", "00:45"),
            ("BRC", 640, "03:30", "03:40"),
            ("ST", 735, "05:05", "05:10"),
            ("MMCT", 925, "08:20", "08:20"),
        ]),
    },
    "12953": {
        "train_number": "12953",
        "train_name": "August Kranti Tejas Rajdhani",
        "stops": _stops([
            ("MMCT", 0, "17:10", "17:10"),
            ("BVI", 25, "17:33", "17:35"),
            ("VAPI", 125, "19:13", "19:15"),
            ("ST", 185, "20:13", "20:18"),
            ("BRC", 280, "21:45", "21:55"),
            ("RTM", 455, "00:42", "00:45"),
            ("KOTA", 630, "03:35", "03:40"),
            ("NZM", 980, "09:30", "09:30"),
        ]),
    },
    "20607": {
        "train_number": "20607",
        "train_name": "Chennai - Mysuru Vande Bharat Express",
        "stops": _stops([
            ("MAS", 0, "05:50", "05:50"),
            ("KPD", 85, "07:13", "07:15"),
            ("SBC", 255, "10:05", "10:10"),
            ("MYS", 375, "12:05", "12:05"),
        ]),
    },
    "20608": {
        "train_number": "20608",
        "train_name": "Mysuru - Chennai Vande Bharat Express",
        "stops": _stops([
            ("MYS", 0, "13:05", "13:05"),
            ("SBC", 110, "14:50", "14:55"),
            ("KPD", 285, "17:48", "17:50"),
            ("MAS", 375, "19:20", "19:20"),
        ]),
    },
    "12007": {
        "train_number": "12007",
        "train_name": "Chennai - Mysuru Shatabdi Express",
        "stops": _stops([
            ("MAS", 0, "06:00", "06:00"),
            ("KPD", 95, "07:33", "07:35"),
            ("SBC", 275, "10:30", "10:35"),
            ("MYS", 400, "12:40", "12:40"),
        ]),
    },
    "12008": {
        "train_number": "12008",
        "train_name": "Mysuru - Chennai Shatabdi Express",
        "stops": _stops([
            ("MYS", 0, "14:15", "14:15"),
            ("SBC", 115, "16:05", "16:10"),
            ("KPD", 300, "19:13", "19:15"),
            ("MAS", 405, "21:00", "21:00"),
        ]),
    },
    "12301": {
        "train_number": "12301",
        "train_name": "Howrah - New Delhi Rajdhani Express",
        "stops": _stops([
            ("HWH", 0, "16:50", "16:50"),
            ("ASN", 130, "18:58", "19:00"),
            ("DHN", 175, "19:43", "19:48"),
            ("GAYA", 325, "22:13", "22:18"),
            ("DDU", 460, "00:25", "00:35"),
            ("PRYJ", 560, "02:08", "02:10"),
            ("CNB", 685, "04:10", "04:15"),
            ("NDLS", 1030, "10:00", "10:00"),
        ]),
    },
    "12302": {
        "train_number": "12302",
        "train_name": "New Delhi - Howrah Rajdhani Express",
        "stops": _stops([
            ("NDLS", 0, "16:50", "16:50"),
            ("CNB", 290, "21:35", "21:40"),
            ("PRYJ", 415, "23:43", "23:45"),
            ("DDU", 525, "01:30", "01:40"),
            ("GAYA", 665, "03:50", "03:55"),
            ("DHN", 810, "06:15", "06:20"),
            ("ASN", 860, "07:08", "07:10"),
            ("HWH", 1025, "09:55", "09:55"),
        ]),
    },
    "12805": {
        "train_number": "12805",
        "train_name": "Janmabhoomi Express",
        "stops": _stops([
            ("VSKP", 0, "06:20", "06:20"),
            ("RJY", 175, "09:13", "09:15"),
            ("BZA", 310, "11:25", "11:35"),
            ("GNT", 345, "12:03", "12:05"),
            ("SC", 615, "16:30", "16:35"),
            ("LPI", 660, "17:20", "17:20"),
        ]),
    },
    "12806": {
        "train_number": "12806",
        "train_name": "Janmabhoomi Express",
        "stops": _stops([
            ("LPI", 0, "06:20", "06:20"),
            ("SC", 40, "06:55", "07:00"),
            ("GNT", 300, "11:18", "11:20"),
            ("BZA", 340, "11:55", "12:05"),
            ("RJY", 475, "14:13", "14:15"),
            ("VSKP", 680, "17:40", "17:40"),
        ]),
    },
    "12718": {
        "train_number": "12718",
        "train_name": "Ratnachal Express",
        "stops": _stops([
            ("VSKP", 0, "12:55", "12:55"),
            ("AKP", 30, "13:23", "13:25"),
            ("TUNI", 75, "14:08", "14:10"),
            ("SLO", 115, "14:48", "14:50"),
            ("RJY", 160, "15:33", "15:35"),
            ("TDD", 195, "16:08", "16:10"),
            ("EE", 230, "16:43", "16:45"),
            ("BZA", 315, "18:10", "18:10"),
        ]),
    },
    "12717": {
        "train_number": "12717",
        "train_name": "Ratnachal Express",
        "stops": _stops([
            ("BZA", 0, "06:15", "06:15"),
            ("EE", 50, "07:03", "07:05"),
            ("TDD", 85, "07:38", "07:40"),
            ("RJY", 120, "08:13", "08:15"),
            ("SLO", 165, "08:58", "09:00"),
            ("TUNI", 205, "09:38", "09:40"),
            ("AKP", 250, "10:23", "10:25"),
            ("VSKP", 305, "11:20", "11:20"),
        ]),
    },
}


def lookup_train(train_number: str) -> dict[str, Any] | None:
    """Return a copy of the cached official schedule for train_number if known."""
    clean = str(train_number).strip()
    record = TRAIN_SCHEDULES.get(clean)
    if record is None:
        return None
    running_days = list(record.get("running_days") or WEEKDAY_SHORT)
    return {
        "train_number": record["train_number"],
        "train_name": record["train_name"],
        "running_days": running_days,
        "stops": [dict(stop) for stop in record["stops"]],
        "source": "catalog",
    }


def find_trains_between(from_code: str, to_code: str) -> list[dict[str, Any]]:
    """Find real trains in the schedule catalog whose stop list covers from_code -> to_code."""
    orig = str(from_code).strip().upper()
    dest = str(to_code).strip().upper()
    if not orig or not dest or orig == dest:
        return []

    matches: list[dict[str, Any]] = []
    for train in TRAIN_SCHEDULES.values():
        stops = train["stops"]
        from_idx = next((i for i, s in enumerate(stops) if s["code"] == orig), None)
        to_idx = next((i for i, s in enumerate(stops) if s["code"] == dest), None)
        if from_idx is not None and to_idx is not None and from_idx < to_idx:
            from_stop = stops[from_idx]
            to_stop = stops[to_idx]
            duration = max(30, int(to_stop["offset_minutes"]) - int(from_stop["offset_minutes"]))
            matches.append(
                {
                    "train_number": train["train_number"],
                    "train_name": train["train_name"],
                    "from_station": orig,
                    "to_station": dest,
                    "departure_time": from_stop["departure_time"],
                    "arrival_time": to_stop["arrival_time"],
                    "scheduled_duration_minutes": duration,
                    "stops_count": to_idx - from_idx,
                    "via_hub": None,
                    "mode": "DIRECT_RAIL",
                    "source": "catalog",
                }
            )
    return matches
