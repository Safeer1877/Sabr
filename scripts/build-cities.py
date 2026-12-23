#!/usr/bin/env python3
"""Builds app/src/main/assets/prayer/cities.tsv from GeoNames' cities15000.zip (CC BY 4.0).

Usage: python3 scripts/build-cities.py cities15000.zip
Download: https://download.geonames.org/export/dump/cities15000.zip
"""

import re
import sys
import zipfile
from pathlib import Path

OUTPUT = Path(__file__).resolve().parent.parent / "app/src/main/assets/prayer/cities.tsv"
HEADER = (
    "# Cities from GeoNames (https://www.geonames.org), licensed under CC BY 4.0. "
    "Shortened by scripts/build-cities.py.\n"
)
ARABIC = re.compile("[\u0600-\u06ff]")
NOT_A_PLACE_OF_ITS_OWN = {"PPLX", "PPLQ", "PPLH", "PPLW"}  # districts, abandoned, historical, destroyed
LARGE = 100_000
VERY_LARGE = 1_000_000


def is_latin_name(name):
    return name.isascii() and 3 < len(name) < 20 and name[0].isupper() and not name.isupper()


def city(line):
    fields = line.rstrip("\n").split("\t")
    name, ascii_name, alternates = fields[1], fields[2], fields[3].split(",")
    population = int(fields[14])
    if fields[7] in NOT_A_PLACE_OF_ITS_OWN or "|" in name:
        return None
    limit = 14 if population >= VERY_LARGE else 6 if population >= LARGE else 0
    latin = [a for a in alternates if is_latin_name(a) and a not in (name, ascii_name)][:limit]
    arabic = [a for a in alternates if ARABIC.search(a)][:4]
    others = ([ascii_name] if ascii_name != name else []) + latin + arabic
    row = [name, "|".join(dict.fromkeys(others)), fields[8], f"{float(fields[4]):.4f}", f"{float(fields[5]):.4f}", fields[17]]
    return population, "\t".join(row)


def main():
    with zipfile.ZipFile(sys.argv[1]) as archive:
        lines = archive.read("cities15000.txt").decode("utf-8").split("\n")
    cities = [c for c in map(city, filter(None, lines)) if c]
    cities.sort(key=lambda c: -c[0])
    OUTPUT.write_text(HEADER + "".join(row + "\n" for _, row in cities), encoding="utf-8")
    print(f"{len(cities)} cities, {OUTPUT.stat().st_size} bytes")


if __name__ == "__main__":
    main()
