#!/usr/bin/env python3
"""
Build app/src/main/assets/airports.tsv from OurAirports (public domain).

    python3 -I design/airports/gen_airports.py <airports.csv> [zone.tab] [out.tsv]

Source: https://davidmegginson.github.io/ourairports-data/airports.csv
Keeps airports with an IATA code and scheduled service. OurAirports has no time zones, so each
airport gets one from the IANA zone.tab: Australian airports by state (with Broken Hill and Lord
Howe exceptions), everything else by the nearest zone city in the same country. That is right for
single-zone countries and nearly always right elsewhere; fix outliers in OVERRIDES.

Output columns (tab-separated, UTF-8, header line first):
iata  name  city  country  lat  lon  tz  size(L/M/S)
"""
import csv
import re
import math
import sys

AU_STATE_TZ = {
    "AU-NSW": "Australia/Sydney", "AU-ACT": "Australia/Sydney", "AU-VIC": "Australia/Melbourne",
    "AU-QLD": "Australia/Brisbane", "AU-SA": "Australia/Adelaide", "AU-WA": "Australia/Perth",
    "AU-TAS": "Australia/Hobart", "AU-NT": "Australia/Darwin",
}
NY, CHI, DEN, PHX, LA = "America/New_York", "America/Chicago", "America/Denver", "America/Phoenix", "America/Los_Angeles"
# US states / Canadian provinces -> the zones they can use; the nearest of those is picked.
REGION_ZONES = {
    **{f"US-{s}": [NY] for s in "CT DE DC GA ME MD MA NH NJ NY NC OH PA RI SC VT VA WV".split()},
    "US-MI": [NY, "America/Detroit", "America/Menominee"], "US-IN": ["America/Indiana/Indianapolis", CHI],
    "US-KY": ["America/Kentucky/Louisville", CHI], "US-FL": [NY, CHI], "US-TN": [NY, CHI],
    **{f"US-{s}": [CHI] for s in "AL AR IL IA LA MN MS MO OK WI".split()},
    "US-TX": [CHI, DEN], "US-KS": [CHI, DEN], "US-NE": [CHI, DEN], "US-ND": [CHI, DEN], "US-SD": [CHI, DEN],
    **{f"US-{s}": [DEN] for s in "CO MT NM UT WY".split()},
    "US-ID": ["America/Boise", LA], "US-OR": [LA, "America/Boise"], "US-AZ": [PHX],
    **{f"US-{s}": [LA] for s in "CA NV WA".split()},
    "US-AK": ["America/Anchorage", "America/Juneau", "America/Nome", "America/Adak"], "US-HI": ["Pacific/Honolulu"],
    "CA-BC": ["America/Vancouver"], "CA-AB": ["America/Edmonton"], "CA-SK": ["America/Regina"],
    "CA-MB": ["America/Winnipeg"], "CA-ON": ["America/Toronto", "America/Winnipeg"], "CA-QC": ["America/Toronto"],
    "CA-NB": ["America/Moncton"], "CA-NS": ["America/Halifax"], "CA-PE": ["America/Halifax"],
    "CA-NL": ["America/St_Johns", "America/Goose_Bay"], "CA-YT": ["America/Whitehorse"],
    "CA-NT": ["America/Edmonton"], "CA-NU": ["America/Iqaluit", "America/Rankin_Inlet", "America/Cambridge_Bay"],
}
# iata -> tz for known exceptions to the rules above.
OVERRIDES = {
    "BHQ": "Australia/Broken_Hill",  # NSW but on Adelaide time
    "LDH": "Australia/Lord_Howe",
    "NLK": "Pacific/Norfolk",
    "XCH": "Indian/Christmas",
    "CCK": "Indian/Cocos",
}
SIZE = {"large_airport": "L", "medium_airport": "M", "small_airport": "S"}
SUFFIXES = [
    " International Airport", " Domestic Airport", " Regional Airport", " Municipal Airport",
    " Airport", " Aerodrome", " Airfield", " Air Base", " Airstrip",
]


def parse_coord(s):
    """zone.tab ISO 6709: +DDMM+DDDMM or +DDMMSS+DDDMMSS."""
    i = max(s.rfind("+"), s.rfind("-"))
    lat, lon = s[:i], s[i:]

    def conv(v, deg_digits):
        sign = -1 if v[0] == "-" else 1
        v = v[1:]
        d, m, sec = int(v[:deg_digits]), int(v[deg_digits:deg_digits + 2]), int(v[deg_digits + 2:] or 0)
        return sign * (d + m / 60 + sec / 3600)

    return conv(lat, 2), conv(lon, 3)


def load_zones(path):
    by_country = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            lat, lon = parse_coord(parts[1])
            for cc in parts[0].split(","):
                by_country.setdefault(cc, []).append((lat, lon, parts[2]))
    return by_country


def haversine(a_lat, a_lon, b_lat, b_lon):
    p = math.pi / 180
    h = math.sin((b_lat - a_lat) * p / 2) ** 2 + math.cos(a_lat * p) * math.cos(b_lat * p) * math.sin((b_lon - a_lon) * p / 2) ** 2
    return 2 * 6371 * math.asin(math.sqrt(h))


def clean_name(name):
    for s in SUFFIXES:
        if name.endswith(s):
            return name[: -len(s)].strip()
    return name.strip()


def main():
    src = sys.argv[1]
    zone_tab = sys.argv[2] if len(sys.argv) > 2 else "/usr/share/zoneinfo/zone.tab"
    out = sys.argv[3] if len(sys.argv) > 3 else "app/src/main/assets/airports.tsv"
    zones = load_zones(zone_tab)
    all_zones = [z for zs in zones.values() for z in zs]
    rows, seen = [], set()
    with open(src, encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f):
            iata = (r["iata_code"] or "").strip().upper()
            if len(iata) != 3 or not iata.isalpha() or iata in seen:
                continue
            if r["scheduled_service"] != "yes" or r["type"] not in SIZE:
                continue
            lat, lon = float(r["latitude_deg"]), float(r["longitude_deg"])
            cc = r["iso_country"]
            tz = OVERRIDES.get(iata) or (AU_STATE_TZ.get(r["iso_region"]) if cc == "AU" else None)
            if tz is None and r["iso_region"] in REGION_ZONES:
                allowed = set(REGION_ZONES[r["iso_region"]])
                candidates = [z for z in all_zones if z[2] in allowed]
                if candidates:
                    tz = min(candidates, key=lambda z: haversine(lat, lon, z[0], z[1]))[2]
            if tz is None:
                candidates = zones.get(cc) or all_zones
                tz = min(candidates, key=lambda z: haversine(lat, lon, z[0], z[1]))[2]
            city = re.sub(r"\s*\(.*?\)", "", (r["municipality"] or "")).split("/")[0].strip() or clean_name(r["name"])
            fields = [iata, clean_name(r["name"]), city, cc, f"{lat:.4f}", f"{lon:.4f}", tz, SIZE[r["type"]]]
            if any("\t" in x or "\n" in x for x in fields):
                continue
            seen.add(iata)
            rows.append(fields)
    rows.sort(key=lambda x: x[0])
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        f.write("iata\tname\tcity\tcountry\tlat\tlon\ttz\tsize\n")
        for x in rows:
            f.write("\t".join(x) + "\n")
    print(f"{len(rows)} airports -> {out}")


if __name__ == "__main__":
    main()
