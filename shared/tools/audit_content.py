#!/usr/bin/env python3
"""Fail if anything shipped to players carries content unfit for a children's game.

The generators already filter, but a filter only protects what it is run over.
This checks the committed files themselves, so a word added to a category list by
hand, or a definition edited in place, is caught before it ships.

Usage:  python3 shared/tools/audit_content.py
"""

import glob
import os
import sys

import wordsafety

HERE = os.path.dirname(os.path.abspath(__file__))
RAW = os.path.join(os.path.dirname(os.path.dirname(HERE)), "shared", "wordlists")


def main():
    problems = []

    for path in sorted(glob.glob(os.path.join(RAW, "wordlist*.dat")) +
                       glob.glob(os.path.join(RAW, "category_*.dat"))):
        name = os.path.basename(path)
        with open(path, encoding="utf-8") as fh:
            for n, line in enumerate(fh, 1):
                word = line.strip().lower()
                if word and wordsafety.blocked_word(word):
                    problems.append(f"{name}:{n}: blocked word {word!r}")
                elif word and wordsafety.contested_word(word):
                    problems.append(f"{name}:{n}: contested word {word!r}")

    for name in ("definitions.dat", "definitions_core.dat"):
        path = os.path.join(RAW, name)
        if not os.path.exists(path):
            continue
        with open(path, encoding="utf-8") as fh:
            for n, line in enumerate(fh, 1):
                line = line.rstrip("\n")
                if not line or line.startswith("#"):
                    continue
                word, _, text = line.partition("\t")
                if wordsafety.unsuitable_word(word):
                    problems.append(f"{name}:{n}: unsuitable headword {word!r}")
                if wordsafety.blocked_text(text):
                    problems.append(f"{name}:{n}: {word!r} is defined using "
                                    f"{wordsafety.first_match(text)!r}")

    if problems:
        for p in problems[:40]:
            print(f"  {p}", file=sys.stderr)
        if len(problems) > 40:
            print(f"  ... and {len(problems) - 40} more", file=sys.stderr)
        print(f"\n{len(problems)} problem(s). These lists are used by children; "
              f"see shared/tools/wordsafety.py.", file=sys.stderr)
        return 1

    print("  shipped words and definitions are clean")
    return 0


if __name__ == "__main__":
    sys.exit(main())
