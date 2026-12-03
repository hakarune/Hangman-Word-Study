# Hangman Word Study

A free and open-source spelling and vocabulary tool: **hangman, flash cards, and your
own word lists.** Built for studying, not just for playing.

The Android app is finished and released. Web, Apple and e-ink firmware targets are
planned — see [docs/architecture.md](docs/architecture.md) for how they fit together
and why there is no shared runtime.

| Target | Language | Status |
| --- | --- | --- |
| Android — phone, tablet, TV, e-ink readers | Java | **released** |
| Web / desktop | HTML + JS | planned |
| iPhone, iPad, Apple TV | Swift | planned |
| ESP32 e-ink (XtEInk X4) | C++ | planned |

## The Android app

**One APK that runs properly on phones, tablets, Android TV and e-ink readers.**

Guessing is done with an on-screen letter grid rather than a text field, so a TV
remote's D-pad and an e-reader's page buttons work as well as a touchscreen. The
artwork is vector, so it stays sharp on a 4K television and crisp on e-paper.

No ads, no analytics, no trackers, no network access at runtime.

---

## Features

- **Six graded word lists** — sight words through college — plus the full dictionary
  and a "surprise me" mode that picks a different grade each round.
- **Thirteen themed lists** — countries, animals, food, colours, body, school, nature, clothing,
  jobs, transport, sports, space and around the house. The theme is shown above the
  word, which is the hint a plain round never gives you.
- **Adjustable difficulty** — 6 to 16 wrong guesses. Six against twenty-six letters
  means losing most rounds, which is no good for studying, so longer rounds simply
  build more of the robot.
- **A free hint each round**, revealing one letter you have not tried.
- **Definitions** when a round ends, so a word you lost to is a word you learned.
- **Flash card mode** over the same lists — word to meaning, or meaning to word.
- **Read aloud**, with an auto mode that speaks each clue and result on its own. The
  voice follows the script, so Cyrillic is read in Russian and kana in Japanese.
- **Any script.** Latin, Cyrillic, kana, Han and Hangul are all guessable.
- **Word-length limit**, so you can cap how long a word may be.
- **Your own word lists** — as many as you like, each named. Create them by hand or
  import a `.txt` or `.csv`, edit them, export them, delete them.
- **Study several lists at once.** Revising anatomy and astronomy? Keep them separate,
  then select both and study the combined set.
- **Definitions and categories in your own lists**, so subject vocabulary no dictionary
  covers still gets explained, and each word can carry its own hint.
- **Works without a touchscreen.** Full D-pad navigation; focus is drawn as a thick
  border rather than a ripple, because a ripple is invisible across a living room and
  on e-paper alike.
- **E-ink mode** — pure black and white, no animations. Enabled by default on
  recognised e-ink hardware, and available everywhere.
- **Ten themes** — Material light and dark, two for e-ink, and five playful ones,
  each with its own palette, typeface and robot colours.
- English and Brazilian Portuguese.

## Installing

Grab an APK from the [Releases](../../releases) page, or from the **Actions** tab for a
build of the latest commit.

## Playing

- Tap or click a letter to guess it. Used letters stay visible but grey out, so the grid
  never develops holes you can't navigate past.
- Press the robot, or **Menu → New game**, to start over.
- Wrong letters are listed under the word.
- Each wrong guess adds a piece to the robot. Complete the robot and you lose.

## Music

A quiet loop plays while you play, off a switch in Settings with its own volume,
and it ducks automatically whenever a word is read aloud. It is generated, not
licensed: `shared/tools/generate_music.py` composes it from scratch, so the track
carries this project's own licence with nothing to attribute. The loop is
seamless because the reverb is applied as a circular convolution and every note
wraps past the end into the start — the two usual reasons a loop clicks or dips.

## Content in the built-in lists

This app is used by children — the sight-word list exists because five-year-olds
learn from it — so the lists and definitions it ships with stay clear of sexual
content, slurs and adult subject matter. `shared/tools/wordsafety.py` holds the
rules; the generators apply them, and `shared/tools/audit_content.py` re-checks
the committed files in CI so a word added by hand is caught too. The bias is
towards removing too much: a missing word costs a player nothing.

There are two standards in that file. `BLOCKED_WORDS` is explicit content.
`CONTESTED_WORDS` is a second, separate list: subject matter that is not
explicit but that a general-audience children's game has no reason to raise —
gambling, alcohol, tobacco, the occult, graphic violence, and the social and
political arguments adults are having. It is applied evenhandedly, with no side
taken: "communist" and "conservative" both go, "patriarchy" and "supremacy"
both go. A spelling game loses nothing by leaving the argument alone.

Ordinary words that merely have a contested first sense are kept and defined in
their plain meaning instead — "union" is the act of joining, "revolution" is one
complete turn. Religious vocabulary is deliberately untouched: church, bible,
pray, faith, angel, hymn, psalm, gospel and scripture are all present and
defined plainly.

This applies to the **built-in** lists only. Imported lists are never filtered —
what belongs on your own device is your decision.

Definitions come from two places. `shared/wordlists/definitions_core.dat` is
written by hand and wins over everything else: WordNet is a lexical database of
content words and has no entry at all for "the", "and" or "she", while the
entries it does have for short function words are the wrong sense entirely —
"me" is the state of Maine, "a" the angstrom, "am" the element americium. Those
are the first words a child learning to read meets. Everything else comes from
Princeton WordNet, whose licence permits redistribution, with the sense chosen by
tag count from a hand-tagged corpus rather than by database order.

Every graded list — sight, beginner, elementary, middle and high — is fully
defined. The college list, which is the long tail of the dictionary, is at 89%.

## Word lists and difficulty

**Menu → Settings → Word list** chooses what you're guessing from:

| List | Words | Roughly |
| --- | ---: | --- |
| Sight words | 311 | Dolch sight words |
| Beginner | 284 | the most common short words |
| Elementary | 1,042 | common words up to 7 letters |
| Middle school | 2,076 | up to 10 letters; contractions start here |
| High school | 2,161 | up to 13 letters |
| College | 25,885 | the long tail |
| All words | 40,845 | everything |
| Surprise me | — | a different grade every round |

**Settings → Wrong guesses allowed** sets how forgiving a round is, from the classic 6
up to 16. Easier lists default to the generous end and harder ones to the classic six,
and the setting overrides either — practising hard words forgivingly is a legitimate way
to study, so difficulty and patience are separate dials.

**Settings → Show the gallows** draws the gallows behind the robot. It follows the
difficulty by default: the classic six-guess round gets it, the forgiving tiers aimed at
younger players get the robot on its own.

**Settings → Limit word length** caps word length. If the cap excludes everything in the
chosen list, the game says so and falls back to the full list rather than refusing to
start.

The graded lists are generated rather than hand-maintained. `shared/tools/generate_wordlists.py`
bands the bundled dictionary by word frequency and length; change a threshold, re-run it,
and review the diff. CI runs it with `--check`, so the committed lists can never drift
from the rules that produced them. The frequency ranking it bands against is not in the
working tree (see [CREDITS.md](CREDITS.md)) — the script downloads it from a pinned
commit and verifies a SHA-256, so regenerating needs network access.

### Your own word lists

**Settings → My word lists** is where you create, import, edit, export and delete them.
There is no limit worth worrying about, and each one is independent — importing a second
list does not touch the first.

**Settings → Word lists** then selects any combination of them, the graded lists and the
themes. Pick two and you study the combined pool, which is the point: a student revising
two subjects keeps them apart for drilling and together for review.

Built-in lists cannot be edited. They ship inside the APK and an update replaces them
wholesale, so any change you made would vanish at the next install. Deleting one of your
own asks twice — the second time you type the name back — because it is the only
irreversible thing in the app.

#### File formats

A plain text file with one entry per line:

```
i
am
a
word
list
```

Commas work as separators too, so `cat, dog, bird` on one line is three words.

**With a header row** — recommended, and what export writes:

```
word,category,definition
heart,organ,it pumps blood around the body
lung,organ,you breathe with it
```

Columns may be `word`, `category` and `definition`, in any order and in any
combination — `word` alone, `word,definition`, `word,category`, or all three. Unknown
columns are ignored, so a sheet exported from somewhere else usually imports untouched.
`term`, `translation`, `meaning`, `topic` and `hint` are understood as aliases.

**Why the header matters.** Without one the shape has to be guessed, and
`heart,organ` could be two words or a word and its meaning — it is read as two words.
A list of word-and-translation pairs (`rojo,red`) therefore *needs* a header to import
correctly. With one, nothing is guessed.

Tabs always separate columns, so a tab-separated file is never ambiguous, and a
definition containing a comma survives export and re-import because fields are quoted.

Entries may contain spaces, hyphens, apostrophes and accented characters; anything that
is not a lowercase letter is shown from the start rather than being guessable. Other
punctuation is stripped. Lines beginning with `#` are ignored. The keyboard is built from
the letters your list actually uses, so a list in another language gets the right keys.

> Older versions read `wordlist.dat` from the root of the sd card. Android 10's scoped
> storage made that impossible, which is why the app now asks you to pick the file —
> it needs no storage permission at all. You can still point the picker at the same
> file; the app copies it into its own storage so it keeps working if you later move or
> delete the original.

## Studying another language

Put the foreign word in the `definition` or `category` column and the English in
`word`, and the game gives you the foreign word as the clue:

```
word,category,definition
cat,动物,猫
```

That works for any language, including ones with no alphabet to guess letter by
letter — Chinese has thousands of characters, so guessing one at a time is not a game,
but using it as the clue is.

If the script *does* have a small alphabet you can guess in it directly. Russian (33
letters) and Japanese kana (~46) both work: the keyboard is built from whatever letters
your list actually uses.

## Reading aloud

**Settings → Read aloud** adds a speaker button for the clue during play and the answer
once the round ends. **Read automatically** speaks both without being asked, which is
what you want on a television.

The voice is chosen from the script of the text, so a Russian word gets a Russian voice
rather than an English one mangling it. If the device has no engine for that language
the app stays quiet rather than reading it wrong.

Speech is off by default on e-ink readers, which rarely have a usable speaker, and the
option disables itself entirely when no text-to-speech engine is installed.

## Themes

**Settings → Theme** offers ten:

| | |
| --- | --- |
| Follow the system | light or dark, as the device says |
| Material Light / Material Dark | pick one and stay there |
| E-ink — black and white | pure monochrome, animations off |
| E-ink — colour (Kaleido) | for colour e-paper; see below |
| Zoo, Panda, Space, KPop, Blue Dog | playful palettes and handwriting fonts |

A theme is a palette, a typeface and a set of robot colours — nothing more. The robot
is tinted a part at a time from the theme's own attributes, so a new theme is a block
of colours in `themes_kids.xml` and one line in `Themes.java`, with no new artwork.
That is also why e-ink can collapse the whole figure to black without a separate set
of drawings.

The colour e-ink palette is deliberately blunt. Kaleido-style panels put a colour
filter over a greyscale display, which eats most of the saturation and brightness, so
only strong dark hues survive. It will look heavy-handed on an LCD and correct on the
hardware it is for.

Fonts are [Comic Neue](https://github.com/crozynski/comicneue), Patrick Hand, Finger
Paint and Gloria Hallelujah, all SIL Open Font License.

## E-ink readers

Two themes target e-paper: **E-ink — black and white**, and **E-ink — colour** for
Kaleido-style panels. Both switch animations off and use serif type, which e-ink
renders better than thin sans curves. Recognised e-ink hardware (Onyx/Boox, Tolino,
PocketBook, Nook and others) gets the black-and-white theme by default, and any device
can select either.

Boox and PocketBook devices run Android, so this APK installs on them directly.

## Building

Requires JDK 17 and the Android SDK. Nothing else — the project is plain Java, and its
runtime dependencies are a short list of AndroidX libraries declared in
`app/build.gradle`.

```sh
cd android
./gradlew assembleDebug     # app/build/outputs/apk/debug/
./gradlew test lint         # JVM unit tests and resource/lint checks
```

The word lists live in `shared/wordlists/` and are shared with the other targets. A
Gradle task copies them into a generated resource directory at build time, so there is
only ever one copy on disk.

`.github/workflows/build-apk.yml` runs the same commands on pushes to `main`, on `v*`
tags and on pull requests, and uploads the APK as a workflow artifact.

Minimum Android version is 5.0 (API 21), kept deliberately low so older e-ink readers
are still supported. This is why `androidx.core` is pinned to 1.17.0 — from 1.18.0 it
requires API 23.

### Release signing

Release builds are signed only when four environment variables are present, so nothing
secret lives in the repository.

If you already have a keystore, `shared/tools/setup-signing.sh` does the whole setup — it reads
the password from the terminal rather than an argument (keeping it out of your shell
history), verifies it, discovers the key alias and sets all four GitHub secrets:

```sh
./shared/tools/setup-signing.sh /path/to/release.keystore
```

To generate a fresh key first:

```sh
keytool -genkeypair -v -keystore hangman-release.keystore \
  -alias hangman -keyalg RSA -keysize 4096 -validity 10000
```

Either way the repository secrets under **Settings → Secrets and variables → Actions**
end up as:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | base64 of the keystore file |
| `KEYSTORE_PASSWORD` | the keystore password |
| `KEY_ALIAS` | the key alias |
| `KEY_PASSWORD` | the key password |

Pushing a `v*` tag then builds a signed APK and attaches it to a GitHub Release.

**Keep the keystore backed up outside the repository.** Losing it means never being able
to ship an update that installs over an existing copy of the app. `.gitignore` excludes
`*.keystore` and `*.b64`.

## Artwork

Everything is vector, which is what keeps it sharp on a 4K television and clean on
e-paper.

The robot is drawn as a character sheet in `art/new hangman parts/`, with every body
part laid out on one canvas. `shared/tools/generate_robot_parts.py` cuts that sheet into one
drawable per part — it rasterises the art, labels connected components of ink, and
assigns each subpath to the component it falls inside, because bounding boxes alone
merge parts that overlap without touching. Arms arrive with hands attached and legs with
boots, each as a single unbroken outline, so those are clipped at the wrist and ankle
and the sheet's standalone spares are laid over the join. That is what lets hands, feet
and ears be their own steps as the robot assembles.

Edit the sheet, re-run the tool, review the diff. CI runs it with `--check` so the
committed drawables can never drift from the art they came from.

The launcher icon lives in `art/new icon/`. The adaptive icon splits it into a gradient
background and the white line art as the foreground — using the whole badge as the
foreground would double-mask it, since the launcher applies its own shape. The wordmark
is dropped from the icon because at 48dp it is unreadable.

## Licence

**GPL-3.0-or-later.** Copyright (C) 2026 hakarune. Full text in [LICENSE](LICENSE).

Anyone may use, study, share and modify this app — but anyone who distributes a modified
version must release their source under the GPL too. It cannot be taken closed-source,
and a fork that adds advertising has to publish its code.

See [COPYRIGHT](COPYRIGHT) for the formal notice and [CREDITS.md](CREDITS.md) for the
third-party components shipped inside the APK. The same information is in the app under
**Menu → About**, because a file in a repository does not travel with an installed APK.

## History

Version 2.0 was a ground-up rewrite. Everything here — the game logic, the word lists,
the artwork, the build and the packaging — was written for this project.

The repository moved from `Hangman-Android` once the app stopped being only a hangman
game and only an Android one. The old repository has since been deleted.

Several design choices are deliberate and worth knowing before changing them: minSdk
stays at 21 so older e-ink readers keep working, which is why `androidx.core` is pinned;
guessing is a letter grid rather than a text field so a D-pad can drive it; and the
artwork is vector so it survives both a 4K television and an e-paper panel.
