#!/usr/bin/env python3
"""Gather the Apple app's bundle resources from shared/wordlists.

Same principle as the web generator, and it imports that one's theme reader
rather than repeating it: the palettes are defined once, in the Android theme
XML, and every platform takes them from there.

Word lists are copied as-is. The .dat format is plain text - one word per line,
or word<TAB>definition - so Swift reads it with no conversion and there is no
third copy of the data to drift.

Nothing it writes is committed; see apple/.gitignore. CI runs it before building.

Usage:  python3 shared/tools/generate_apple_resources.py [--check]
"""

import argparse
import glob
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from generate_web_data import (BUILTIN, CATEGORY_NAMES, LISTS, THEME_ORDER,
                               frame_insets, theme_palettes)

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, "apple", "Resources")
ANDROID_RES = os.path.join(ROOT, "android", "app", "src", "main", "res")


def build_catalogue():
    out = []
    for list_id, filename, label in BUILTIN:
        path = os.path.join(LISTS, filename)
        count = sum(1 for line in open(path, encoding="utf-8") if line.strip())
        out.append({"id": list_id, "file": filename, "label": label,
                    "count": count, "kind": "graded"})
    for path in sorted(glob.glob(os.path.join(LISTS, "category_*.dat"))):
        name = os.path.basename(path)
        key = name[len("category_"):-len(".dat")]
        count = sum(1 for line in open(path, encoding="utf-8") if line.strip())
        out.append({"id": f"category_{key}", "file": name,
                    "label": CATEGORY_NAMES.get(key, key.title()),
                    "count": count, "kind": "category"})
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()

    catalogue = build_catalogue()
    themes = theme_palettes()
    insets = frame_insets()
    for tid, theme in themes.items():
        if tid in insets:
            theme["frameInsets"] = insets[tid]
    ordered = [themes[t] for t in THEME_ORDER]

    if args.check:
        print(f"  would stage {len(catalogue)} lists and {len(ordered)} themes")
        return 0

    os.makedirs(OUT, exist_ok=True)
    staged = 0
    for name in [b[1] for b in BUILTIN] + [os.path.basename(p) for p in
                                           glob.glob(os.path.join(LISTS, "category_*.dat"))]:
        shutil.copy2(os.path.join(LISTS, name), os.path.join(OUT, name))
        staged += 1
    shutil.copy2(os.path.join(LISTS, "definitions.dat"),
                 os.path.join(OUT, "definitions.dat"))
    staged += 1

    with open(os.path.join(OUT, "lists.json"), "w", encoding="utf-8") as fh:
        json.dump(catalogue, fh, ensure_ascii=False)
    with open(os.path.join(OUT, "themes.json"), "w", encoding="utf-8") as fh:
        json.dump(ordered, fh, ensure_ascii=False)

    art = os.path.join(ANDROID_RES, "drawable-nodpi")
    for path in sorted(glob.glob(os.path.join(art, "theme_*.webp"))):
        shutil.copy2(path, os.path.join(OUT, os.path.basename(path)))
        staged += 1
    music = os.path.join(ANDROID_RES, "raw", "music_calm.ogg")
    if os.path.exists(music):
        shutil.copy2(music, os.path.join(OUT, "music_calm.ogg"))
        staged += 1

    total = sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT))
    print(f"  {staged + 2} resources staged, {total / 1024 / 1024:.1f} MB")
    return 0


if __name__ == "__main__":
    sys.exit(main())
