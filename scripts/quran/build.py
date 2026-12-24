#!/usr/bin/env python3
"""Packs the Qur'an, its translations and the hadiths for the app. Not one word is changed on the way.

    build.py SOURCE    SOURCE holds what was downloaded from the publishers:

    quran/uthmani.txt, quran/clean.txt   https://tanzil.net/download (Uthmani, and simple clean for searching)
    quran/data.xml                       https://tanzil.net/res/text/metadata/quran-data.xml
    quran/list.json                      https://quranenc.com/api/v1/translations/list
    hadith/categories-en.json, hadith/{en,ar,ur}-ID.json
                                         https://hadeethenc.com/api/v1/ (categories/list, hadeeths/one)

The translations are taken as the files QuranEnc publishes. The script stops if an ayah is missing anywhere.
"""
import csv, glob, io, json, pathlib, re, sys, urllib.request, xml.etree.ElementTree as xml

SOURCE = pathlib.Path(sys.argv[1])
ASSETS = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/assets"
AYAHS = 6236
TRANSLATIONS = ["english_saheeh", "urdu_junagarhi"]
# An explanation in Arabic, which QuranEnc gives only sura by sura: quran/arabic_moyassar-SURA.json from
# https://quranenc.com/api/v1/translation/sura/arabic_moyassar/SURA
MOYASSAR = """Translation Info:
# At-Tafsir Al-Muyassar
# Language: Arabic
# Translation ID: arabic_moyassar
# Issued by the King Fahd Complex for Printing the Holy Quran in Madinah
# Source: https://quranenc.com
# URL: https://quranenc.com/en/browse/arabic_moyassar"""
# Hadiths that are neither authentic nor good are left out.
SOUND = re.compile(r"authentic|good|hasan|sahih|sound|صحيح|صحیح|حسن|حَسَن", re.I)
WEAK = re.compile(r"weak|da'if|ضعيف|ضعیف", re.I)


def one_line(text):
    text = re.sub(r"\r\n?", "\n", (text or "").strip())
    assert "\\" not in text
    return text.replace("\t", " ").replace("\n", "\\n")


def save(path, text):
    rows = [row for row in csv.reader(io.StringIO(text)) if len(row) >= 5 and row[0].isdigit()]
    assert len(rows) == AYAHS and all(row[3].strip() for row in rows), path
    path.write_text(text, "utf-8")


def quran():
    out = ASSETS / "quran"
    for name in ("uthmani", "clean"):
        text = (SOURCE / f"quran/{name}.txt").read_text("utf-8")
        verses = [line for line in text.split("\n") if re.match(r"\d+\|\d+\|", line)]
        assert len(verses) == AYAHS and "PLEASE DO NOT REMOVE" in text, name
        (out / f"{name}.txt").write_text(text, "utf-8")
    root = xml.parse(SOURCE / "quran/data.xml").getroot()
    lines = ["# Names and divisions of the Qur'an. (C) 2008-2009 Tanzil.info, CC BY 3.0, https://tanzil.net"]
    for sura in root.iter("sura"):
        lines.append("\t".join(["S", *(sura.get(k) for k in ("ayas", "name", "tname", "ename", "type"))]))
    for kind, tag in (("J", "juz"), ("P", "page"), ("D", "sajda")):
        lines += [f"{kind}\t{part.get('sura')}\t{part.get('aya')}" for part in root.iter(tag)]
    (out / "divisions.tsv").write_text("\n".join(lines) + "\n", "utf-8")

    listed = {t["key"]: t for t in json.loads((SOURCE / "quran/list.json").read_text())["translations"]}
    for key in TRANSLATIONS:
        request = urllib.request.Request(listed[key]["csv_url"], headers={"User-Agent": "Sabr"})
        with urllib.request.urlopen(request, timeout=120) as answer:
            text = answer.read().decode("utf-8-sig")
        save(out / f"{key}.csv", text)
    table = io.StringIO()
    write = csv.writer(table, lineterminator="\n").writerow
    write([MOYASSAR, "", "", "", ""])
    write(["id", "sura", "aya", "translation", "footnotes"])
    for sura in range(1, 115):
        for row in json.loads((SOURCE / f"quran/arabic_moyassar-{sura}.json").read_text())["result"]:
            write([row["id"], row["sura"], row["aya"], row["translation"], row["footnotes"]])
    save(out / "arabic_moyassar.csv", table.getvalue())
    catalogue = ["# Translations published by QuranEnc, https://quranenc.com: key, language, direction, title."]
    catalogue += ["\t".join([t["key"], t["language_iso_code"], t["direction"], one_line(t["title"])]) for t in listed.values()]
    catalogue.append("arabic_moyassar\tar\trtl\tالتفسير الميسر - مجمع الملك فهد")
    (out / "translations.tsv").write_text("\n".join(catalogue) + "\n", "utf-8")


def hadiths():
    out = ASSETS / "hadith"
    note = "# From the Encyclopedia of Translated Prophetic Hadiths, https://hadeethenc.com. Texts are unchanged."
    for language in ("en", "ar", "ur"):
        texts, more = [note], [note]
        found = [json.loads(pathlib.Path(p).read_text()) for p in glob.glob(str(SOURCE / f"hadith/{language}-*.json"))]
        for h in sorted(found, key=lambda h: int(h["id"])):
            if not SOUND.search(h["grade"]) or WEAK.search(h["grade"]):
                print(language, h["id"], "left out:", h["grade"][:80])
                continue
            texts.append("\t".join([h["id"], ",".join(h["categories"]), *(one_line(h[k]) for k in ("title", "hadeeth", "attribution", "grade"))]))
            hints = "\\n".join(one_line(hint) for hint in h.get("hints") or [])
            more.append("\t".join([h["id"], one_line(h["explanation"]), hints]))
        (out / f"{language}.tsv").write_text("\n".join(texts) + "\n", "utf-8")
        (out / f"{language}-more.tsv").write_text("\n".join(more) + "\n", "utf-8")
        print(language, len(texts) - 1, "hadiths")


quran()
hadiths()
