#!/usr/bin/env python3
"""Builds app/src/main/assets/prayer/cities.tsv from GeoNames' cities15000.zip (CC BY 4.0).

Usage: python3 scripts/build-cities.py cities15000.zip
Download: https://download.geonames.org/export/dump/cities15000.zip
"""

import re
import sys
import unicodedata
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


# Arabic, Urdu and Persian keyboards type different letters for the same sound; treat them as one.
SAME_LETTERS = str.maketrans("\u06c1\u06be\u06d5\u0629\u06cc\u0649\u06a9", "\u0647\u0647\u0647\u0647\u064a\u064a\u0643")


def fold(text):
    """The spelling a search compares, worked out here so that a slow phone has nothing to prepare.

    CityDirectory folds what the user types in the same way; CityDirectoryTest holds the two together.
    """
    letters = unicodedata.normalize("NFKD", text.strip())
    return "".join(c for c in letters if not unicodedata.category(c).startswith("M")).lower().translate(SAME_LETTERS)


def spellings(names):
    return "".join("|" + folded for folded in dict.fromkeys(map(fold, names)) if folded)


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
    row = [name, spellings([name] + others), fields[8], f"{float(fields[4]):.4f}", f"{float(fields[5]):.4f}", fields[17]]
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
