#!/usr/bin/env python3
"""Generate the graded word lists shipped in shared/wordlists/.

The lists are generated rather than hand-maintained so the banding rules stay
auditable and tunable: change a threshold here, re-run, and review the diff.

Inputs
  shared/wordlists/wordlist.dat   the bundled 2of12-derived list (40,845 entries)
  tools/frequency-list.txt            frequency-ranked English, downloaded on demand
                                      and kept out of the working tree: the upstream
                                      terms discourage commercial use, which has no
                                      place in a GPLv3 repository. It is a build-time
                                      input and never ships in the APK; the words
                                      themselves come from public-domain 12dicts.
                                      (It does remain in pre-removal commits - see
                                      CREDITS.md.)

Outputs (one word per line, lowercase, sorted)
  wordlist_sight.dat  _beginner  _elementary  _middle  _high  _college

"wordlist.dat" itself stays as the "All" list and is not rewritten.

Usage:  python3 shared/tools/generate_wordlists.py [--check]
        --check verifies the committed .dat files match what would be generated
        and leaves them untouched. The CI-friendly form. It may still populate
        the gitignored frequency cache below, which is outside the repo's
        tracked files - it is not a no-op on the filesystem.
"""

import argparse
import hashlib
import os
import re
import sys
import urllib.request

import wordsafety

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))   # repo root
RAW = os.path.join(ROOT, "shared", "wordlists")
FREQ_LIST = os.path.join(HERE, "frequency-list.txt")
# Pinned to a commit, not a branch: this ranking decides which word lands in which
# grade, so an upstream edit would silently change the shipped lists and make --check
# report files stale that nobody had touched. The checksum is the real guarantee; the
# commit SHA just makes the fetch reproducible.
FREQ_COMMIT = "d0736d492489198e4f9d650c7ab4143bc14c1e9e"
FREQ_SHA256 = "ee2d83651fbb91642bbed2bd30ead404c2cfbdfece01dacf284af6ea47795811"
FREQ_URL = ("https://raw.githubusercontent.com/first20hours/google-10000-english/"
            + FREQ_COMMIT + "/google-10000-english-usa-no-swears.txt")

# Dolch sight words (Edward Dolch, 1936 - public domain). The canonical 220
# service words plus the 95 nouns. Kept verbatim and verified against the
# frequency data below rather than trusted blindly.
DOLCH_SERVICE = """
a and away big blue can come down find for funny go help here i in is it jump
little look make me my not one play red run said see the three to two up we
where yellow you
all am are at ate be black brown but came did do eat four get good have he into
like must new no now on our out please pretty ran ride saw say she so soon that
there they this too under want was well went what white who will with yes
after again an any as ask by could every fly from give going had has her him his
how just know let live may of old once open over put round some stop take thank
them then think walk were when
always around because been before best both buy call cold does don't fast first
five found gave goes green its made many off or pull read right sing sit sleep
tell their these those upon us use very wash which why wish work would write your
about better bring carry clean cut done draw drink eight fall far full got grow
hold hot hurt if keep kind laugh light long much myself never only own pick seven
shall show six small start ten today together try warm
""".split()

DOLCH_NOUNS = """
apple baby back ball bear bed bell bird birthday boat box boy bread brother cake
car cat chair chicken children coat corn cow day dog doll door duck egg eye farm
farmer father feet fire fish floor flower game garden girl grass ground hand head
hill home horse house kitty leg letter man men milk money morning mother name nest
night paper party picture pig rabbit rain ring robin school seed sheep shoe sister
snow song squirrel stick street sun table thing time top toy tree watch water way
wind window wood
""".split()


def load_frequency():
    """Rank -> position in a frequency-ordered list. Lower is more common."""
    # The cached copy is checked too, not just freshly downloaded bytes. The cache
    # lives at a gitignored path, so a stale or edited file would otherwise silently
    # change which words land in which grade with nothing to catch it.
    data = None
    if os.path.exists(FREQ_LIST):
        with open(FREQ_LIST, "rb") as fh:
            data = fh.read()
        if hashlib.sha256(data).hexdigest() != FREQ_SHA256:
            print("cached frequency list failed its checksum; re-downloading",
                  file=sys.stderr)
            data = None

    if data is None:
        print("fetching frequency list...", file=sys.stderr)
        try:
            with urllib.request.urlopen(FREQ_URL, timeout=60) as response:
                data = response.read()
        except Exception as exc:
            raise SystemExit(
                "Could not download the frequency list from\n  " + FREQ_URL
                + "\nIt is a build-time input, kept out of the tree; see"
                + " CREDITS.md.\nOriginal error: " + repr(exc))
        digest = hashlib.sha256(data).hexdigest()
        if digest != FREQ_SHA256:
            raise SystemExit(
                "Frequency list checksum mismatch.\n  expected " + FREQ_SHA256
                + "\n  got      " + digest
                + "\nRefusing to regenerate word lists from unexpected input.")
        with open(FREQ_LIST, "wb") as fh:
            fh.write(data)

    rank = {}
    for i, line in enumerate(data.decode("utf-8").splitlines()):
        word = line.strip().lower()
        if word and word not in rank:
            rank[word] = i
    return rank


def load_bundled():
    """The bundled dictionary, with anything unfit for a children's game removed.

    Filtering here rather than per list means every band inherits it. It mattered:
    "gay" had landed in beginner, "lesbian" and "sexual" in elementary - a list
    aimed at seven-year-olds - purely because they are common enough words for the
    frequency bands to pick up. Nothing about the banding was going to catch that.

    Running this again over an already-filtered wordlist.dat is a no-op, so the
    file stays stable and --check stays honest.
    """
    with open(os.path.join(RAW, "wordlist.dat"), encoding="utf-8") as fh:
        words = [w for w in (line.strip().lower() for line in fh) if w]
    kept = [w for w in words
            if not wordsafety.unsuitable_word(w) and w not in NOT_WORDS]
    removed = len(words) - len(kept)
    if removed:
        print(f"  removed {removed} words unfit for a children's game",
              file=sys.stderr)
    return kept


MIN_LEN = 3

# Entries the frequency list carries that are not words anyone should be asked to
# spell: clipped forms, a transcribed hesitation, a baseball team. They come from
# web text, where "def" and "lib" are common for reasons that have nothing to do
# with English vocabulary.
NOT_WORDS = {
    "bio", "def", "h'm", "hist", "hon", "lib", "mag", "rec", "sox", "tony",
}

# Letters plus the two marks that belong in a word. Permitted from middle school
# upwards; the earlier grades stay strictly alphabetic.
PUNCT_WORD = re.compile(r"^[a-z]+[-'][a-z]+$")


def band(words, rank, max_rank, max_len, allow_punct, taken):
    """Words inside a frequency and length window, minus anything already banded.

    Multi-word entries are always excluded: they make for poor graded practice
    and the spaces give away the word boundary. Words under MIN_LEN are dropped
    too - a two-letter hangman round is over before it starts.
    """
    out = []
    for w in words:
        if w in taken or " " in w or not MIN_LEN <= len(w) <= max_len:
            continue
        if w.isalpha():
            r = rank.get(w)
            if r is None or r > max_rank:
                continue
        elif allow_punct and PUNCT_WORD.match(w):
            # Contractions and possessives are admitted on length alone. The
            # frequency corpus strips apostrophes, so "aren't" has no rank to
            # test against and would otherwise never reach any band.
            pass
        else:
            continue
        out.append(w)
    return out


def build():
    rank = load_frequency()
    words = load_bundled()
    known = set(words)

    # Sight words: Dolch, filtered to single plain words. Hyphens and spaces are
    # held back for middle school and above, so "good-bye" and "santa claus" drop.
    sight = sorted({w.lower() for w in DOLCH_SERVICE + DOLCH_NOUNS
                    if w.isalpha()})

    # Cross-check the hand-entered Dolch tables. A word absent from both the
    # frequency data and the bundled dictionary is almost certainly a typo above;
    # a word missing from only one of them is merely uncommon (several Dolch
    # nouns, "squirrel" among them, fall outside a 10k frequency list).
    suspect = [w for w in sight if w not in rank and w not in known]
    if suspect:
        print("WARNING: unrecognised sight words, check for typos: "
              + ", ".join(suspect), file=sys.stderr)

    lists = {"sight": sight}
    taken = set(sight)
    for name, max_rank, max_len, punct in [
        ("beginner", 1000, 5, False),
        ("elementary", 3000, 7, False),
        ("middle", 6000, 10, True),
        ("high", 10000, 13, True),
    ]:
        b = sorted(band(words, rank, max_rank, max_len, punct, taken))
        lists[name] = b
        taken.update(b)

    # College is the long tail: real words the frequency list never reached.
    lists["college"] = sorted(
        w for w in words
        if (w.isalpha() or PUNCT_WORD.match(w))
        and w not in taken and rank.get(w, 10 ** 9) > 10000
        and len(w) >= 7
    )

    # "All" is a playable selection in its own right, so it ships filtered as
    # well; it is written from the same already-filtered source.
    lists["all"] = sorted(words)

    check(lists, known)
    return lists


def check(lists, known):
    """Fail loudly rather than shipping a list that would break the game."""
    for name, words in lists.items():
        assert words, f"{name} is empty"
        assert len(words) == len(set(words)), f"{name} has duplicates"
        assert all(w == w.strip().lower() for w in words), f"{name} not normalised"
        if name == "all":
            # "All" is the bundled dictionary as it comes, not a band built to the
            # rules below: it keeps its multi-word and two-letter entries.
            continue
        assert all(" " not in w for w in words), f"{name} has multi-word entries"
        assert name == "sight" or all(len(w) >= MIN_LEN for w in words), \
            f"{name} has words shorter than {MIN_LEN} letters"

    for name in ("sight", "beginner", "elementary"):
        bad = [w for w in lists[name] if not w.isalpha()]
        assert not bad, f"{name} should be punctuation-free, found {bad[:5]}"

    assert not [w for w in lists["all"] if wordsafety.unsuitable_word(w)], \
        "the All list still contains an unsuitable word"

    graded = ["beginner", "elementary", "middle", "high", "college"]
    for i, a in enumerate(graded):
        for b in graded[i + 1:]:
            overlap = set(lists[a]) & set(lists[b])
            assert not overlap, f"{a} and {b} overlap: {sorted(overlap)[:5]}"

    # Average length should rise monotonically across the grades; if it does not,
    # the banding thresholds have stopped meaning anything.
    avgs = [sum(map(len, lists[g])) / len(lists[g]) for g in graded]
    assert avgs == sorted(avgs), f"grade bands are not ordered by length: {avgs}"

    unknown = [w for w in lists["sight"] if w not in known]
    if unknown:
        print(f"note: {len(unknown)} sight words are not in the bundled list "
              f"(expected - Dolch includes words 2of12 omits)", file=sys.stderr)


def path_for(name):
    if name == "all":
        return os.path.join(RAW, "wordlist.dat")
    return os.path.join(RAW, f"wordlist_{name}.dat")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true",
                    help="verify the committed .dat files match; do not rewrite them")
    args = ap.parse_args()

    lists = build()
    stale = False
    for name, words in sorted(lists.items()):
        body = "\n".join(words) + "\n"
        path = path_for(name)
        if args.check:
            current = open(path, encoding="utf-8").read() if os.path.exists(path) else None
            if current != body:
                print(f"STALE: {os.path.basename(path)}", file=sys.stderr)
                stale = True
        else:
            with open(path, "w", encoding="utf-8") as fh:
                fh.write(body)
        avg = sum(map(len, words)) / len(words)
        print(f"  {name:11} {len(words):6} words   avg length {avg:.1f}")

    if args.check and stale:
        print("\nCommitted word lists are out of date; re-run without --check.",
              file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
