#!/usr/bin/env python3
"""Writes the iPhone app's texts from the Android app's own files, so both always say the same.

Only the texts the Swift code uses are taken. `ios/strings.tsv` adds the few that iPhone alone needs.
With --check nothing is written, and it fails if the written files are not up to date."""
import html
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
APP = ROOT / "ios/Sabr"
FOLDERS = {"en": "values", "ar": "values-ar", "ur": "values-ur"}


def plain(text):
    """What an Android resource says, without Android's own escapes."""
    text = html.unescape(re.sub(r"\s+", " ", text)).strip()
    if len(text) > 1 and text[0] == text[-1] == '"':
        text = text[1:-1]  # Android's way to keep a space at the end.
    text = re.sub(r"\\u([0-9A-Fa-f]{4})", lambda found: chr(int(found[1], 16)), text)
    return text.replace("\\n", "\n").replace("\\'", "'").replace('\\"', '"')


def for_apple(text):
    """Android's %s and %d are %@ and %lld on iPhone."""
    text = re.sub(r"%(\d+\$)?s", lambda found: f"%{found[1] or ''}@", text)
    return re.sub(r"%(\d+\$)?(0?\d*)d", lambda found: f"%{found[1] or ''}{found[2]}lld", text)


def android(folder):
    """The texts of one language. Those that are the same in every language stand only in the first."""
    texts = {}
    if folder != FOLDERS["en"]:
        source = (RES / FOLDERS["en"] / "strings.xml").read_text(encoding="utf-8")
        for name, text in re.findall(r'<string name="(\w+)" translatable="false">(.*?)</string>', source, re.S):
            texts[name] = plain(text)
    for file in ("strings.xml", "hijri_months.xml"):
        source = (RES / folder / file).read_text(encoding="utf-8")
        for name, text in re.findall(r'<string name="(\w+)"[^>]*>(.*?)</string>', source, re.S):
            texts[name] = plain(text)
        for name, forms in re.findall(r'<plurals name="(\w+)"[^>]*>(.*?)</plurals>', source, re.S):
            for form, text in re.findall(r'<item quantity="(\w+)">(.*?)</item>', forms, re.S):
                texts[f"{name}#{form}"] = plain(text)
        for name, items in re.findall(r'<string-array name="(\w+)"[^>]*>(.*?)</string-array>', source, re.S):
            for number, text in enumerate(re.findall(r"<item>(.*?)</item>", items, re.S), 1):
                texts[f"{name.removesuffix('s')}_{number}"] = plain(text)
    return texts


def apple():
    columns = {"en": {}, "ar": {}, "ur": {}}
    for line in (ROOT / "ios/strings.tsv").read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#"):
            key, *texts = line.split("\t")
            for language, text in zip(columns, texts, strict=True):
                columns[language][key] = text
    return columns


def used():
    """The keys in the code, and the beginnings of those that are put together while the app runs."""
    code = "\n".join(file.read_text(encoding="utf-8") for file in sorted(APP.rglob("*.swift")))
    spoken = set(re.findall(r'Say\.(?:text|count)\("(\w+)"', code))
    return spoken, set(re.findall(r'"(\w+)"', code)), tuple(set(re.findall(r'"([a-z]+_(?:[a-z]+_)*)\\\(', code)))


def main():
    spoken, literals, beginnings = used()
    own = apple()
    is_current = True
    for language, folder in FOLDERS.items():
        texts = android(folder) | own[language]
        taken = {k: v for k, v in texts.items() if k.split("#")[0] in literals or k.startswith(beginnings)}
        missing = spoken - {key.split("#")[0] for key in taken}
        if missing:
            sys.exit(f"{language}: no text for {', '.join(sorted(missing))}")
        lines = ["/* Written by scripts/ios-strings.py. Change the Android texts or ios/strings.tsv instead. */"]
        for key, text in sorted(taken.items()):
            text = for_apple(text).replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n")
            lines.append(f'"{key}" = "{text}";')
        target = APP / f"{language}.lproj/Localizable.strings"
        new = "\n".join(lines) + "\n"
        if "--check" in sys.argv:
            is_current &= target.exists() and target.read_text(encoding="utf-8") == new
        else:
            target.parent.mkdir(exist_ok=True)
            target.write_text(new, encoding="utf-8")
    if not is_current:
        sys.exit("The iPhone texts are out of date. Run scripts/ios-strings.py.")


main()
