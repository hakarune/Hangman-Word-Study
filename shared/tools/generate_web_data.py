#!/usr/bin/env python3
"""Turn shared/wordlists into JSON the web app can fetch, and gather its assets.

The point of the shared directory is that the word lists are written once. This
reads exactly what the Android build reads and emits the same content as JSON,
so the two can never drift: there is no second copy of a word list to forget.

Theme palettes are read out of the Android theme XML for the same reason. A
colour changed there reaches the web app on the next build rather than being
re-typed and slowly diverging.

Definitions are sharded by first letter. The whole file is 2 MB, which is a poor
first load, and a round only needs one word's meaning; a shard averages 80 KB and
the service worker pre-caches all of them so offline still works.

Nothing it writes is committed - see web/.gitignore. The Pages workflow runs this
and deploys the result, which keeps generated data out of the repository.

Usage:  python3 shared/tools/generate_web_data.py [--check]
"""

import argparse
import glob
import json
import os
import re
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
LISTS = os.path.join(ROOT, "shared", "wordlists")
ANDROID_RES = os.path.join(ROOT, "android", "app", "src", "main", "res")
WEB = os.path.join(ROOT, "web")
OUT_DATA = os.path.join(WEB, "data")
OUT_ASSETS = os.path.join(WEB, "assets")

# id -> (file, display name). Mirrors WordLists.java; the ids match so a saved
# preference means the same thing on either platform.
BUILTIN = [
    ("sight", "wordlist_sight.dat", "Sight words"),
    ("beginner", "wordlist_beginner.dat", "Beginner"),
    ("elementary", "wordlist_elementary.dat", "Elementary"),
    ("middle", "wordlist_middle.dat", "Middle school"),
    ("high", "wordlist_high.dat", "High school"),
    ("college", "wordlist_college.dat", "College"),
    ("all", "wordlist.dat", "Everything"),
]

CATEGORY_NAMES = {
    "animals": "Animals", "body": "The body", "clothing": "Clothing",
    "colors": "Colours", "countries": "Countries", "food": "Food",
    "house": "The house", "jobs": "Jobs", "nature": "Nature",
    "school": "School", "space": "Space", "sports": "Sports",
    "transport": "Transport",
}

# Theme ids in the order Themes.java declares them, so the cycle button matches.
THEME_ORDER = ["light", "dark", "eink", "eink_colour", "zoo", "panda", "space",
               "kpop", "blue_dog"]
THEME_STYLES = {
    "light": "Theme.Hangman.MaterialLight", "dark": "Theme.Hangman.MaterialDark",
    "eink": "Theme.HangmanEink", "eink_colour": "Theme.Hangman.EinkColour",
    "zoo": "Theme.Hangman.Zoo", "panda": "Theme.Hangman.Panda",
    "space": "Theme.Hangman.Space", "kpop": "Theme.Hangman.KPop",
    "blue_dog": "Theme.Hangman.BlueDog",
}
THEME_LABELS = {
    "light": "Light", "dark": "Dark", "eink": "E-ink", "eink_colour": "E-ink colour",
    "zoo": "Zoo", "panda": "Panda", "space": "Space", "kpop": "K-pop",
    "blue_dog": "Blue dog",
}


def read_lines(path):
    with open(path, encoding="utf-8") as fh:
        return [w for w in (l.strip() for l in fh) if w]


def read_definitions():
    out = {}
    with open(os.path.join(LISTS, "definitions.dat"), encoding="utf-8") as fh:
        for line in fh:
            word, _, text = line.rstrip("\n").partition("\t")
            if word and text:
                out[word] = text
    return out


def theme_palettes():
    """Palettes lifted from the Android theme XML, so the two cannot drift."""
    xml = ""
    for name in ("themes.xml", "themes_catalog.xml", "themes_kids.xml"):
        xml += open(os.path.join(ANDROID_RES, "values", name), encoding="utf-8").read()
    colours = dict(re.findall(r'<color name="(\w+)">(#\w+)</color>',
                              open(os.path.join(ANDROID_RES, "values", "colors.xml"),
                                   encoding="utf-8").read()))

    def resolve(value):
        if value.startswith("@color/"):
            value = colours.get(value[len("@color/"):], "#FF000000")
        if not value.startswith("#"):
            return None
        hexpart = value[1:]
        if len(hexpart) == 8:                     # AARRGGBB -> #RRGGBB
            return "#" + hexpart[2:]
        return "#" + hexpart

    out = {}
    for tid in THEME_ORDER:
        style = THEME_STYLES[tid]
        m = re.search(r'<style name="%s"[^>]*>(.*?)</style>' % re.escape(style),
                      xml, re.S)
        if not m:
            raise SystemExit(f"theme {style} not found in the Android resources")
        body = m.group(1)

        def item(key, fallback=None):
            got = re.search(r'<item name="%s">([^<]+)</item>' % re.escape(key), body)
            return resolve(got.group(1)) if got else fallback

        out[tid] = {
            "id": tid,
            "label": THEME_LABELS[tid],
            "bg": item("android:colorBackground", "#FFFFFF"),
            "ink": item("hangmanInk", "#000000"),
            "bar": item("colorPrimary", "#4A5B6A"),
            "barIcon": item("hangmanBarIcon", "#FFFFFF"),
            "keyFill": item("hangmanKeyFill", "#FFFFFF"),
            "keyFillUsed": item("hangmanKeyFillDisabled", "#DDDDDD"),
            "keyStroke": item("hangmanKeyStroke", "#000000"),
            "keyText": item("hangmanKeyText", "#000000"),
            "keyTextUsed": item("hangmanKeyTextUsed", "#888888"),
            "accent": item("colorAccent", "#4A5B6A"),
            "frame": f"theme_{tid}_frame.webp"
                     if os.path.exists(os.path.join(
                         ANDROID_RES, "drawable-nodpi", f"theme_{tid}_frame.webp")) else None,
            "decorLeft": f"theme_{tid}_decor_left.webp"
                     if os.path.exists(os.path.join(
                         ANDROID_RES, "drawable-nodpi", f"theme_{tid}_decor_left.webp")) else None,
            "decorRight": f"theme_{tid}_decor_right.webp"
                     if os.path.exists(os.path.join(
                         ANDROID_RES, "drawable-nodpi", f"theme_{tid}_decor_right.webp")) else None,
            "backdrop": f"theme_{tid}_backdrop.webp"
                     if os.path.exists(os.path.join(
                         ANDROID_RES, "drawable-nodpi", f"theme_{tid}_backdrop.webp")) else None,
        }
    return out


def frame_insets():
    path = os.path.join(ANDROID_RES, "values", "theme_art.xml")
    if not os.path.exists(path):
        return {}
    text = open(path, encoding="utf-8").read()
    return {m[0]: [float(v) for v in re.findall(r"<item>([\d.]+)</item>", m[1])]
            for m in re.findall(r'<array name="frame_insets_(\w+)">(.*?)</array>',
                                text, re.S)}


def build():
    files = {}
    catalogue = []

    for list_id, filename, label in BUILTIN:
        words = read_lines(os.path.join(LISTS, filename))
        files[f"data/words/{list_id}.json"] = words
        catalogue.append({"id": list_id, "label": label, "count": len(words),
                          "kind": "graded"})

    for path in sorted(glob.glob(os.path.join(LISTS, "category_*.dat"))):
        key = os.path.basename(path)[len("category_"):-len(".dat")]
        words = read_lines(path)
        files[f"data/words/category_{key}.json"] = words
        catalogue.append({"id": f"category_{key}",
                          "label": CATEGORY_NAMES.get(key, key.title()),
                          "count": len(words), "kind": "category"})

    files["data/lists.json"] = catalogue

    definitions = read_definitions()
    shards = {}
    for word, text in definitions.items():
        first = word[0].lower()
        key = first if "a" <= first <= "z" else "_"
        shards.setdefault(key, {})[word] = text
    for key, items in shards.items():
        files[f"data/defs/{key}.json"] = items

    themes = theme_palettes()
    insets = frame_insets()
    for tid, theme in themes.items():
        if tid in insets:
            theme["frameInsets"] = insets[tid]
    files["data/themes.json"] = [themes[t] for t in THEME_ORDER]

    files["data/meta.json"] = {
        "words": sum(len(v) for k, v in files.items() if k.startswith("data/words/")),
        "definitions": len(definitions),
        "lists": len(catalogue),
        "shards": sorted(shards),
    }
    return files


def copy_assets():
    """Theme artwork and the music loop, straight from the Android resources."""
    os.makedirs(OUT_ASSETS, exist_ok=True)
    copied = []
    src_dir = os.path.join(ANDROID_RES, "drawable-nodpi")
    for path in sorted(glob.glob(os.path.join(src_dir, "theme_*.webp"))):
        shutil.copy2(path, os.path.join(OUT_ASSETS, os.path.basename(path)))
        copied.append(os.path.basename(path))
    music = os.path.join(ANDROID_RES, "raw", "music_calm.ogg")
    if os.path.exists(music):
        shutil.copy2(music, os.path.join(OUT_ASSETS, "music_calm.ogg"))
        copied.append("music_calm.ogg")
    return copied


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true",
                    help="build into memory and report; write nothing")
    args = ap.parse_args()

    files = build()
    if args.check:
        meta = files["data/meta.json"]
        print(f"  would write {len(files)} files: {meta['lists']} lists, "
              f"{meta['words']} words, {meta['definitions']} definitions")
        return 0

    total = 0
    for rel, payload in sorted(files.items()):
        path = os.path.join(WEB, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        body = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(body)
        total += len(body.encode("utf-8"))
    assets = copy_assets()
    asset_bytes = sum(os.path.getsize(os.path.join(OUT_ASSETS, a)) for a in assets)
    print(f"  {len(files)} data files, {total / 1024:.0f} KB")
    print(f"  {len(assets)} assets, {asset_bytes / 1024:.0f} KB")
    return 0


if __name__ == "__main__":
    sys.exit(main())
