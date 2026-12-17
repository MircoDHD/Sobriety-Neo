#!/usr/bin/env python3
"""
Checks the translations of Sobriety Neo against the English source strings.

For every language folder (values-xx) next to a source folder (values) it reports:
- strings, plurals and arrays that are missing or not in the source (or not translatable),
- placeholders (%s, %d, %1$s, %%, ...) that differ from the English text,
- HTML tags (<b>, <br>, <u>, ...) that differ from the English text,
- plural quantities that are missing or not used by the language,
- arrays with a different number of items,
- unescaped apostrophes, which break the Android build,
- texts that are still identical to the English source (often forgotten, sometimes correct).

Usage: python3 scripts/check_translations.py [language ...]   (default: all languages found)
Exit code 1 if there is an error. "Same as English" is only a note.

Run it after every change to a translation (see docs/TRANSLATING.md).
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE_DIRS = [
    ROOT / "app/src/main/res",
    ROOT / "app/src/classic/res",
    ROOT / "app/src/neo/res",
    ROOT / "shared/src/androidMain/res",
]

# CLDR plural categories that Android uses for each language (integers only).
PLURALS = {
    "de": {"one", "other"},
    "en": {"one", "other"},
    "es": {"one", "many", "other"},
    "pl": {"one", "few", "many", "other"},
    "uk": {"one", "few", "many", "other"},
    "ru": {"one", "few", "many", "other"},
    "tr": {"one", "other"},
}
# Quantities a language may contain although they are not required.
PLURALS_OPTIONAL = {"es": {"many"}}

PLACEHOLDER = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdfxXc%]")
TAG = re.compile(r"</?([a-zA-Z]+)[^>]*>")


def text_of(el):
    """Inner text of an element including CDATA and nested markup, as written."""
    raw = ET.tostring(el, encoding="unicode")
    inner = raw[raw.index(">") + 1: raw.rindex("<")]
    return inner


def load(path):
    """Returns {key: ("string"|"plurals"|"array", value)} of the translatable entries of a file."""
    entries = {}
    if not path.exists():
        return entries
    root = ET.parse(path).getroot()
    for el in root:
        if el.get("translatable") == "false":
            continue
        name = el.get("name")
        if el.tag == "string":
            entries[name] = ("string", text_of(el))
        elif el.tag == "plurals":
            entries[name] = ("plurals", {item.get("quantity"): text_of(item) for item in el})
        elif el.tag in ("string-array", "array"):
            items = [text_of(item) for item in el]
            if any(i.startswith("@") for i in items):
                continue
            entries[name] = ("array", items)
    return entries


def placeholders(text):
    return sorted(p for p in PLACEHOLDER.findall(text) if p != "%%") + sorted(["%%"] * text.count("%%"))


def tags(text):
    # Decode the escaped form used outside CDATA (&lt;b&gt;) as well.
    decoded = text.replace("&lt;", "<").replace("&gt;", ">")
    return sorted(t.lower() for t in TAG.findall(decoded))


def bad_apostrophe(text):
    if text.startswith('"') and text.endswith('"'):
        return False
    return re.search(r"(?<!\\)'", text) is not None


def check(lang):
    errors, notes = [], []
    base_lang = lang.split("-")[0]
    need = PLURALS.get(base_lang)
    for res in SOURCE_DIRS:
        src_dir = res / "values"
        dst_dir = res / f"values-{lang}"
        if not src_dir.exists():
            continue
        for src_file in sorted(src_dir.glob("*.xml")):
            src = load(src_file)
            if not src:
                continue
            dst_file = dst_dir / src_file.name
            dst = load(dst_file)
            rel = dst_file.relative_to(ROOT)
            partial = lang.startswith("en-")  # British English only overrides what differs
            if not dst:
                if not partial:
                    errors.append(f"{rel}: file missing ({len(src)} entries)")
                continue
            for key in dst:
                if key not in src:
                    errors.append(f"{rel}: '{key}' is not a translatable string of the source")
            for key, (kind, value) in src.items():
                if key not in dst:
                    if not partial:
                        errors.append(f"{rel}: '{key}' missing")
                    continue
                dkind, dvalue = dst[key]
                if dkind != kind:
                    errors.append(f"{rel}: '{key}' is a {dkind}, source is a {kind}")
                    continue
                if kind == "string":
                    pairs = [(value, dvalue)]
                elif kind == "array":
                    if len(value) != len(dvalue):
                        errors.append(f"{rel}: array '{key}' has {len(dvalue)} items, source {len(value)}")
                    pairs = list(zip(value, dvalue))
                else:
                    got = set(dvalue)
                    if need:
                        missing = need - got - PLURALS_OPTIONAL.get(base_lang, set())
                        extra = got - need
                        if missing:
                            errors.append(f"{rel}: plurals '{key}' misses {sorted(missing)}")
                        if extra:
                            errors.append(f"{rel}: plurals '{key}' has unused {sorted(extra)}")
                    other = value.get("other", "")
                    pairs = [(other, v) for v in dvalue.values()]
                for s, d in pairs:
                    if placeholders(s) != placeholders(d):
                        errors.append(f"{rel}: '{key}' placeholders {placeholders(d)} != source {placeholders(s)}")
                    if tags(s) != tags(d):
                        errors.append(f"{rel}: '{key}' HTML tags differ from source")
                    if bad_apostrophe(d):
                        errors.append(f"{rel}: '{key}' has an unescaped apostrophe (write \\')")
                    if not partial and d.strip() == s.strip() and re.search(r"[A-Za-z]{4,}", s):
                        notes.append(f"{rel}: '{key}' same as English: {s[:60]!r}")
    return errors, notes


def main():
    langs = sys.argv[1:]
    if not langs:
        found = set()
        for res in SOURCE_DIRS:
            for d in res.glob("values-*"):
                m = re.fullmatch(r"values-([a-z]{2}(?:-r[A-Z]{2})?)", d.name)
                if m:
                    found.add(m.group(1).replace("-r", "-"))
        langs = sorted(found)
    failed = False
    for lang in langs:
        folder = lang.replace("-", "-r") if "-" in lang else lang
        errors, notes = check(folder)
        print(f"== {lang}: {len(errors)} errors, {len(notes)} same as English")
        for e in errors:
            print("  ERROR", e)
        for n in notes:
            print("  note ", n)
        failed |= bool(errors)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
