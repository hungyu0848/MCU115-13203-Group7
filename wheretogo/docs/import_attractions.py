"""Build the bundled catalogue from Taiwan Tourism Administration dataset 7777."""

import argparse
from collections import Counter, defaultdict, deque
from datetime import date
import json
import math
from pathlib import Path
import re
import unicodedata
from urllib.request import urlopen
from zipfile import ZipFile
import io


SOURCE = "https://data.gov.tw/dataset/7777"
DOWNLOAD = "https://media.taiwan.net.tw/XMLReleaseAll_public/v2.0/Zh_tw/Attraction-json.zip"
OUTPUT = Path(__file__).resolve().parents[1] / "app/src/main/assets/attractions.json"
# County registry codes and approximate coordinate bounds used to reject obvious mismatches.
AREAS = {
    "新北市": ("65000", 24.65, 25.32, 121.25, 122.02, 57),
    "臺北市": ("63000", 24.94, 25.22, 121.44, 121.68, 50),
    "桃園市": ("68000", 24.58, 25.14, 120.96, 121.50, 50),
    "宜蘭縣": ("10002", 24.28, 25.15, 121.28, 122.00, 40),
    "新竹縣": ("10004", 24.43, 25.00, 120.90, 121.42, 20),
    "新竹市": ("10018", 24.71, 24.86, 120.87, 121.03, 10),
    "基隆市": ("10017", 25.03, 25.20, 121.60, 121.86, 20),
}
CURATED = (
    ("淺水灣海濱公園", 25.25147, 121.46991),
    ("白沙灣自然中心", 25.27841, 121.521283),
    ("富貴角", 25.29828, 121.53763),
)
NATURE = {2, 7, 8, 9, 11, 15, 16, 17, 18, 19, 24}
HISTORY = {1, 3, 4, 5, 21, 22, 25}
OUTDOOR = {7, 8, 11, 15, 16, 17, 18, 19, 24}
INDOOR = {25, 27}
FREE = {"免費", "免費入場", "免費參觀", "免門票"}
DAYS = ("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")


def clean(value, limit=180):
    return " ".join(str(value or "").split())[:limit]


def normalized(value):
    return "".join(c for c in unicodedata.normalize("NFKC", value).replace("台", "臺") if c.isalnum())


def fee(row, fee_rows):
    # A listed price can be conditional. Accept only explicit regular/adult admission.
    amounts = {
        item["Price"] for item in fee_rows
        if clean(item.get("Name")) in {"全票", "成人票", "一般票", "普通票"}
        and type(item.get("Price")) is int and item["Price"] > 0
    }
    if len(amounts) == 1:
        return amounts.pop()
    if amounts or row.get("IsAccessibleForFree") == 0:
        return None
    if row.get("IsAccessibleForFree") == 1 or clean(row.get("FeeInfo")) in FREE or any(
        clean(item.get("Name")) in FREE and item.get("Price") == 0 for item in fee_rows
    ):
        return 0
    return None


def opening(row, entries):
    raw = clean(row.get("ServiceTimeInfo"))
    if raw in {"全天開放", "24hr", "24小時開放", "24 小時開放"}:
        return raw, [dict(days=127, start=0, end=1440)]
    windows = []
    explicitly_weekly = bool(entries)
    labels = []
    for item in entries:
        start = re.fullmatch(r"([01]\d|2[0-3]):([0-5]\d)(?::00)?", item.get("StartTime") or "")
        end = re.fullmatch(r"([01]\d|2[0-4]):([0-5]\d)(?::00)?", item.get("EndTime") or "")
        days = sorted(set(item.get("ServiceDays") or []) & set(DAYS), key=DAYS.index)
        if not start or not end or not days or (end[1] == "24" and end[2] != "00"):
            explicitly_weekly = False
            continue
        day_labels = "、".join("週" + "一二三四五六日"[DAYS.index(day)] for day in days)
        labels.append(day_labels + " " + start[0][:5] + "–" + end[0][:5])
        if item.get("EffectiveDate") or item.get("ExpireDate") or re.search(
            r"假日|寒假|暑假|季|公休|例外|預約|國定", clean(item.get("Name")) + clean(item.get("Description"))
        ) or len(days) != len(set(item.get("ServiceDays") or [])):
            explicitly_weekly = False
        windows.append(dict(days=sum(1 << DAYS.index(day) for day in days),
                            start=int(start[1])*60 + int(start[2]), end=int(end[1])*60 + int(end[2])))
    return raw or clean("；".join(labels)), windows if explicitly_weekly else []


def candidate(row, fee_rows, service_rows):
    address = row.get("PostalAddress") or {}
    city = clean(address.get("City")).replace("台", "臺")
    if city not in AREAS:
        return None
    code, south, north, west, east, _ = AREAS[city]
    lat, lon = row.get("PositionLat"), row.get("PositionLon")
    name, town, street = map(clean, (row.get("AttractionName"), address.get("Town"), address.get("StreetAddress")))
    source_id = row.get("AttractionID") or ""
    if (str(address.get("CityCode")) != code or not town or not name or
            not re.fullmatch(r"Attraction_[A-Za-z0-9]+_[A-Za-z0-9]+", source_id) or
            type(lat) not in (float, int) or type(lon) not in (float, int) or
            not south <= lat <= north or not west <= lon <= east or
            row.get("ServiceStatus") != 1 or row.get("IsPublicAccess") == 0):
        return None
    if any(normalized(name) == normalized(n) or (
        math.hypot(lat-y, lon-x) <= .002 and any(key in name and key in n for key in ("淺水灣", "白沙灣", "富貴角")))
           for n, y, x in CURATED):
        return None
    description = clean(row.get("Description"), 140)
    classes = set(row.get("AttractionClasses") or [])
    updated = clean(row.get("UpdateTime"), 10)
    try:
        date.fromisoformat(updated)
    except ValueError:
        return None
    if not classes or not description or classes == {23}:
        return None
    tags = []
    if classes & NATURE: tags.append("NATURE")
    if classes & HISTORY: tags.append("HISTORY")
    if classes & OUTDOOR: tags.append("OUTDOORS")
    if classes & {7, 8, 11, 16, 18, 24}: tags.append("PHOTOGRAPHY")
    if 6 in classes and re.search(r"夜市|老街|漁市|美食", name): tags.append("FOOD")
    duration = row.get("VisitDuration")
    estimated = type(duration) is not int or not 5 <= duration <= 480
    hours, windows = opening(row, service_rows.get(source_id, []))
    return dict(id="tw:" + source_id, name=name, city=city, town=town, address=city + town + street,
                latitude=round(lat, 6), longitude=round(lon, 6), tags=tags, classes=sorted(classes),
                description=description, minutes=(45 if classes & OUTDOOR else 35) if estimated else duration,
                durationEstimated=estimated, fee=fee(row, fee_rows.get(source_id, [])), hours=hours,
                windows=windows, setting=("OUTDOOR" if classes <= OUTDOOR else
                    "INDOOR" if classes <= INDOOR else "UNKNOWN"),
                source=SOURCE, updated=updated)


def build(archive):
    with ZipFile(archive) as z:
        dataset = json.loads(z.read("AttractionList.json"))
        fees = {r["AttractionID"]: r["Fees"] for r in
                json.loads(z.read("AttractionFeeList.json"))["AttractionFees"]}
        service = {r["AttractionID"]: r["ServiceTimes"] for r in
                   json.loads(z.read("AttractionServiceTimeList.json"))["AttractionServiceTimes"]}
    def quality(row):
        return (row["fee"] is not None, bool(row["hours"]), not row["durationEstimated"],
                row["updated"], row["id"])
    by_city = defaultdict(lambda: defaultdict(deque))
    names, ids, coordinates = set(), set(), set()
    candidates = filter(None, (candidate(row, fees, service) for row in dataset["Attractions"]))
    for row in sorted(candidates, key=quality, reverse=True):
        key = (row["city"], normalized(row["name"]))
        point = (round(row["latitude"], 4), round(row["longitude"], 4))
        if key in names or row["id"] in ids or point in coordinates:
            continue
        names.add(key)
        ids.add(row["id"])
        coordinates.add(point)
        by_city[row["city"]][row["town"]].append(row)
    chosen = []
    for city, (*_, quota) in AREAS.items():
        towns = sorted(by_city[city].values(), key=lambda rows: quality(rows[0]), reverse=True)
        for _ in range(quota):
            if not towns:
                break
            town = towns.pop(0)
            chosen.append(town.popleft())
            if town:
                towns.append(town)
    return dict(format=1, revision=dataset["UpdateTime"], source=SOURCE,
                license="https://data.gov.tw/license", spots=chosen)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--zip", type=Path, help="Use an already downloaded official archive")
    parser.add_argument("--output", type=Path, default=OUTPUT)
    args = parser.parse_args()
    if args.zip:
        with args.zip.open("rb") as handle:
            catalogue = build(handle)
    else:
        with urlopen(DOWNLOAD, timeout=30) as response:
            raw = response.read(32*1024*1024 + 1)
        if len(raw) > 32*1024*1024:
            raise ValueError("Unexpectedly large source archive")
        catalogue = build(io.BytesIO(raw))
    if not catalogue["spots"]:
        raise ValueError("Catalogue is empty")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    temporary = args.output.with_suffix(".tmp")
    temporary.write_text(json.dumps(catalogue, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    temporary.replace(args.output)
    counts = Counter(row["city"] for row in catalogue["spots"])
    counts["新北市"] += len(CURATED)
    print(f'{sum(counts.values())} attractions including existing records: {dict(counts)}')


if __name__ == "__main__":
    main()
