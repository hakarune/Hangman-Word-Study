#!/usr/bin/env python3
"""Build shared/wordlists/definitions.dat.

Knowing a word was "aardvark" teaches nothing if you have never met one. Showing
what it meant once the round is over is the difference between a guessing game and
something you learn from, which is what this app is for.

Two sources, in order:

1. definitions_core.dat - written by hand, and authoritative. WordNet is a lexical
   database of content words; it has no entry at all for "the", "and", "of" or
   "she", and the entries it does have for short function words are the wrong ones
   entirely - "me" is the state of Maine, "a" is the angstrom, "am" is americium.
   Those are exactly the words a child learning to read meets first, so they are
   written out properly instead.

2. Princeton WordNet, for everything else. Its licence permits use, copying,
   modification and distribution for any purpose without fee, which is compatible
   with GPLv3. The 16 MB database is NOT committed; it is a build-time input
   downloaded on demand.

Picking the right sense is the whole difficulty, and the previous version got it
wrong. It read data.noun and friends in file order and kept whichever gloss it met
first, under the belief that this was the most common sense. File order is by
synset offset and means nothing of the kind. WordNet records sense frequency in
index.sense, as a tag count from a hand-tagged corpus, and that is what is used
here: highest tag count wins, lowest sense number breaks the tie. That one change
is the difference between "look: a facial expression" and "look: to turn your eyes
towards something".

Everything shown to a player is also checked against wordsafety. A word whose only
senses are explicit is dropped; a word with a cleaner sense available uses that
instead. See that module for why.

Inputs   shared/wordlists/{wordlist_*,category_*}.dat
         shared/wordlists/definitions_core.dat
         shared/tools/wordnet/ (downloaded on demand)
Outputs  shared/wordlists/definitions.dat, "word<TAB>definition" per line

Usage:   python3 shared/tools/generate_definitions.py [--check]
"""

import argparse
import glob
import os
import re
import sys
import tarfile
import urllib.request

import wordsafety

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
RAW = os.path.join(ROOT, "shared", "wordlists")
WORDNET_DIR = os.path.join(HERE, "wordnet")
WORDNET_URL = "https://wordnetcode.princeton.edu/wn3.1.dict.tar.gz"

OUT = os.path.join(RAW, "definitions.dat")
CORE = os.path.join(RAW, "definitions_core.dat")

# Synset type digit in a sense key to the data file that holds it. 5 is an
# adjective satellite, which lives in data.adj alongside the head adjectives.
POS = {1: "noun", 2: "verb", 3: "adj", 4: "adv", 5: "adj"}

MAX_GLOSS = 150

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


def load_core():
    """The hand-written definitions, which override WordNet outright."""
    out = {}
    if not os.path.exists(CORE):
        return out
    for line in open(CORE, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line or line.startswith("#"):
            continue
        word, _, text = line.partition("\t")
        if word and text:
            out[word.strip().lower()] = text.strip()
    return out


def load_senses():
    """Every sense of every lemma, best first.

    Ranked by tag count from index.sense - how often the sense was the intended
    one in a hand-tagged corpus - then by sense number. This is what makes the
    common meaning win; reading the data files in order does not.
    """
    senses = {}
    path = os.path.join(WORDNET_DIR, "dict", "index.sense")
    with open(path, encoding="latin-1") as fh:
        for line in fh:
            parts = line.split()
            if len(parts) < 4:
                continue
            key, offset, number, tag = parts[0], parts[1], parts[2], parts[3]
            lemma, _, rest = key.partition("%")
            try:
                pos = POS[int(rest.split(":")[0])]
                rank = (-int(tag), int(number))
            except (KeyError, ValueError):
                continue
            senses.setdefault(lemma.replace("_", " ").lower(), []).append(
                (rank, pos, offset))
    for v in senses.values():
        v.sort()
    return senses


def load_glosses():
    """Gloss text by (part of speech, synset offset)."""
    out = {}
    for pos in ("noun", "verb", "adj", "adv"):
        path = os.path.join(WORDNET_DIR, "dict", f"data.{pos}")
        if not os.path.exists(path):
            continue
        with open(path, encoding="latin-1") as fh:
            for line in fh:
                if line.startswith("  "):          # licence header
                    continue
                head, _, gloss = line.partition("|")
                if gloss:
                    out[(pos, head.split()[0])] = gloss.strip()
    return out


def tidy(gloss):
    """A gloss as a single readable sentence, or None if it cannot be made one.

    WordNet glosses carry usage examples after the definition and qualifiers in
    front of it. Stripping only the outermost brackets left wreckage on screen -
    "(of quantities) imprecise but fairly close" became "of quantities) imprecise
    but fairly close", a stray bracket and all - so leading qualifiers are removed
    whole, and anything still unbalanced afterwards is rejected rather than shown.
    """
    text = re.split(r';\s*"', gloss)[0]
    text = re.split(r'\s*;\s*', text)[0].strip()
    while True:
        stripped = re.sub(r"^\([^()]*\)\s*", "", text)
        if stripped == text:
            break
        text = stripped
    text = text.replace("`", "'").replace("''", "'").strip().strip('"')
    if text.count("(") != text.count(")"):
        return None
    if not text or len(text) < 3:
        return None
    if len(text) > MAX_GLOSS:
        # Truncating beats discarding. Rejecting anything over the limit silently
        # dropped thousands of perfectly good definitions - "penguin" missed it by
        # five characters - and left the word with nothing at all on screen.
        cut = text[:MAX_GLOSS].rsplit(" ", 1)[0].rstrip(" ,;:")
        if cut.count("(") != cut.count(")"):
            cut = cut[:cut.rfind("(")].rstrip(" ,;:")
        if len(cut) < 20:
            return None
        text = cut + "..."
    return text[0].upper() + text[1:]


# WordNet's own morphology rules, by part of speech. The index holds base forms
# only, so "books", "became" and "bought" are absent from it while "book",
# "become" and "buy" are all there. Irregulars come from the .exc files shipped
# with the database rather than being guessed at.
MORPH_RULES = {
    "noun": [("ses", "s"), ("xes", "x"), ("zes", "z"), ("ches", "ch"),
             ("shes", "sh"), ("men", "man"), ("ies", "y"), ("s", "")],
    "verb": [("ies", "y"), ("es", "e"), ("es", ""), ("ed", "e"), ("ed", ""),
             ("ing", "e"), ("ing", ""), ("s", "")],
    "adj": [("er", ""), ("est", ""), ("er", "e"), ("est", "e")],
    "adv": [],
}


def load_exceptions():
    """Irregular forms, as WordNet lists them: "knew know", "caught catch"."""
    out = {}
    for pos in ("noun", "verb", "adj", "adv"):
        path = os.path.join(WORDNET_DIR, "dict", f"{pos}.exc")
        if not os.path.exists(path):
            continue
        with open(path, encoding="latin-1") as fh:
            for line in fh:
                parts = line.split()
                if len(parts) >= 2:
                    out.setdefault(parts[0], []).extend(parts[1:])
    return out


def base_forms(word, exceptions):
    """Candidate base forms of an inflected word, best guess first."""
    out = []
    for b in exceptions.get(word, []):
        if b not in out:
            out.append(b)
    for rules in MORPH_RULES.values():
        for suffix, replacement in rules:
            if word.endswith(suffix) and len(word) - len(suffix) >= 2:
                cand = word[:len(word) - len(suffix)] + replacement
                if cand and cand != word and cand not in out:
                    out.append(cand)
    return out


def target_words():
    words = set()
    # wordlist.dat is the "All" selection and is deliberately listed separately:
    # the wordlist_*.dat glob does not match it, so for a long time the largest
    # list in the app - and the default one - was the only one with no
    # definitions generated for it at all.
    for path in sorted(glob.glob(os.path.join(RAW, "wordlist*.dat")) +
                       glob.glob(os.path.join(RAW, "category_*.dat"))):
        with open(path, encoding="utf-8") as fh:
            words |= {w for w in (l.strip().lower() for l in fh) if w}
    return words


def build():
    ensure_wordnet()
    core = load_core()
    senses = load_senses()
    glosses = load_glosses()
    exceptions = load_exceptions()
    wanted = target_words()

    out = []
    stats = {"core": 0, "wordnet": 0, "unsafe": 0, "none": 0}
    for word in sorted(wanted):
        if wordsafety.unsuitable_word(word):
            stats["unsafe"] += 1
            continue
        if word in wordsafety.CONTESTED_SENSE:
            # An ordinary word whose first dictionary sense is the contested one.
            # Keeping the word and giving it its plain meaning beats dropping it.
            out.append((word, wordsafety.CONTESTED_SENSE[word]))
            stats["core"] += 1
            continue
        if word in core:
            out.append((word, core[word]))
            stats["core"] += 1
            continue
        chosen = None
        # The word itself first; failing that, the word it is an inflection of.
        # Showing "book" for "books" teaches the word either way, and it lifts
        # coverage of the children's lists from the low nineties to near complete.
        #
        # Candidate stems are tried commonest first, not in rule order. Stripping
        # "-ing" yields both "doe" and "do" for "doing", and rule order reached
        # "doe" first - so "doing" was defined as the US Department of Energy.
        # Tag count settles it: "do" is vastly the more common word.
        stems = sorted(base_forms(word, exceptions),
                       key=lambda c: senses.get(c, [((0, 0), "", "")])[0][0])
        for candidate in [word] + stems:
            for _, pos, offset in senses.get(candidate, []):
                text = tidy(glosses.get((pos, offset), ""))
                # Skip a sense whose wording is not for a children's game and try
                # the next one down: most words that trip this have an ordinary
                # sense too.
                if text and not wordsafety.blocked_text(text):
                    chosen = text
                    break
            if chosen:
                break
        if chosen and "\t" not in chosen and "\n" not in chosen:
            out.append((word, chosen))
            stats["wordnet"] += 1
        else:
            stats["none"] += 1
    assert out, "no definitions matched - is WordNet present?"
    return out, len(wanted), stats


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true",
                    help="verify the committed file matches; write nothing")
    args = ap.parse_args()

    lines, wanted, stats = build()
    body = "".join(f"{w}\t{d}\n" for w, d in lines)

    if args.check:
        current = open(OUT, encoding="utf-8").read() if os.path.exists(OUT) else None
        if current != body:
            print("STALE: definitions.dat", file=sys.stderr)
            return 1
        print(f"  definitions.dat is current ({len(lines)} of {wanted} words)")
        return 0

    with open(OUT, "w", encoding="utf-8") as fh:
        fh.write(body)
    print(f"  {len(lines)} definitions for {wanted} words, {len(body) // 1024} KB")
    print(f"    hand-written {stats['core']}, WordNet {stats['wordnet']}, "
          f"blocked headwords {stats['unsafe']}, no usable sense {stats['none']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
