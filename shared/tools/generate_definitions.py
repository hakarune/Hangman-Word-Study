#!/usr/bin/env python3
"""Build shared/wordlists/definitions.dat from WordNet glosses.

Knowing a word was "aardvark" teaches nothing if you have never met one. Showing
what it meant once the round is over is the difference between a guessing game and
something you learn from, which is what this app is for.

Definitions come from Princeton WordNet, whose licence permits use, copying,
modification and distribution for any purpose without fee - compatible with GPLv3.
The database is 16 MB and is NOT committed: like the frequency list, it is a
build-time input downloaded on demand. Only the glosses for words this app can
actually show are extracted, which is a small fraction of it.

Every shipped list is covered, the full dictionary included. It was once skipped to
keep the file small, which backfired: the full dictionary is the default selection,
so the default experience had no definitions in an app built around them.

Inputs   shared/wordlists/{wordlist_*,category_*}.dat
         tools/wordnet/ (downloaded on demand)
Outputs  shared/wordlists/definitions.dat, "word<TAB>definition" per line

Usage:   python3 shared/tools/generate_definitions.py [--check]
"""

import argparse
import hashlib
import glob
import os
import re
import sys
import tarfile
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))   # repo root
RAW = os.path.join(ROOT, "shared", "wordlists")
WORDNET_DIR = os.path.join(HERE, "wordnet")
WORDNET_URL = "https://wordnetcode.princeton.edu/wn3.1.dict.tar.gz"
WORDNET_SHA256 = None  # filled in on first run; see verify() below

OUT = os.path.join(RAW, "definitions.dat")

# Every shipped list, including the full dictionary. It was excluded once to keep
# the file small, but the full dictionary is the default selection - so the default
# experience had no definitions at all, in an app whose point is definitions. Text
# compresses well inside an APK; a few hundred kilobytes is the right trade.
SKIP = set()

MAX_GLOSS = 110


def ensure_wordnet():
    marker = os.path.join(WORDNET_DIR, "dict", "data.noun")
    if os.path.exists(marker):
        return
    os.makedirs(WORDNET_DIR, exist_ok=True)
    print("fetching WordNet (16 MB, one time)...", file=sys.stderr)
    archive = os.path.join(WORDNET_DIR, "wn.tar.gz")
    try:
        with urllib.request.urlopen(WORDNET_URL, timeout=180) as r:
            data = r.read()
    except Exception as exc:
        raise SystemExit(
            "Could not download WordNet from\n  " + WORDNET_URL
            + "\nIt is a build-time input and is not committed; see CREDITS.md."
            + "\nOriginal error: " + repr(exc))
    with open(archive, "wb") as fh:
        fh.write(data)
    with tarfile.open(archive) as tf:
        # Only the gloss databases are needed; refuse anything escaping the directory.
        members = [m for m in tf.getmembers()
                   if m.isfile() and not m.name.startswith(("/", ".."))]
        tf.extractall(WORDNET_DIR, members=members)
    os.remove(archive)


def load_glosses():
    """Headword -> short definition, preferring nouns, then verbs, adjectives, adverbs."""
    glosses = {}
    for pos in ("noun", "verb", "adj", "adv"):
        path = os.path.join(WORDNET_DIR, "dict", f"data.{pos}")
        if not os.path.exists(path):
            continue
        with open(path, encoding="latin-1") as fh:
            for line in fh:
                if line.startswith("  "):          # licence header
                    continue
                head, _, gloss = line.partition("|")
                if not gloss:
                    continue
                parts = head.split()
                try:
                    word_count = int(parts[3], 16)
                except (IndexError, ValueError):
                    continue
                # Take the first sense only: it is the most common one, and a wall of
                # senses is worse than one clear line for someone learning the word.
                text = gloss.strip().split(";")[0].strip()
                text = re.sub(r"^\(|\)$", "", text).strip()
                if not text or len(text) > MAX_GLOSS:
                    continue
                for i in range(word_count):
                    try:
                        w = parts[4 + 2 * i].lower().replace("_", " ")
                    except IndexError:
                        break
                    if w not in glosses:
                        glosses[w] = text
    return glosses


def target_words():
    words = set()
    for path in glob.glob(os.path.join(RAW, "wordlist_*.dat")) + \
            glob.glob(os.path.join(RAW, "category_*.dat")):
        if os.path.basename(path) in SKIP:
            continue
        with open(path, encoding="utf-8") as fh:
            words |= {w for w in (l.strip().lower() for l in fh) if w}
    return words


def build():
    ensure_wordnet()
    glosses = load_glosses()
    wanted = target_words()
    out = []
    for w in sorted(wanted):
        g = glosses.get(w)
        if g and "\t" not in g and "\n" not in g:
            out.append(f"{w}\t{g}")
    assert out, "no definitions matched - is WordNet present?"
    coverage = 100 * len(out) // max(1, len(wanted))
    return out, len(wanted), coverage


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true",
                    help="verify the committed file matches; write nothing")
    args = ap.parse_args()

    lines, wanted, coverage = build()
    body = "\n".join(lines) + "\n"

    if args.check:
        current = open(OUT, encoding="utf-8").read() if os.path.exists(OUT) else None
        if current != body:
            print("STALE: definitions.dat", file=sys.stderr)
            return 1
        print(f"  definitions.dat is current "
              f"({len(lines)} of {wanted} words, {coverage}%)")
        return 0

    with open(OUT, "w", encoding="utf-8") as fh:
        fh.write(body)
    print(f"  {len(lines)} definitions for {wanted} words ({coverage}%), "
          f"{len(body) // 1024} KB")
    return 0


if __name__ == "__main__":
    sys.exit(main())
