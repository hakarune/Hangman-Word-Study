# Credits

**Hangman** is written and maintained by **hakarune**.

Copyright (C) 2026 hakarune, licensed GPL-3.0-or-later. See [LICENSE](LICENSE) and
[COPYRIGHT](COPYRIGHT).

## Word lists and data

- **2of12** from the [12dicts](http://wordlist.aspell.net/12dicts-readme/) word lists by
  Alan Beale, placed in the public domain with a request for acknowledgment — which this
  is. This is the dictionary the game draws its words from.
- **Dolch sight words** (Edward Dolch, 1936) — public domain. Used for the "Sight words"
  difficulty.
- **[google-10000-english](https://github.com/first20hours/google-10000-english)** by
  Josh Kaufman — the frequency ranking that decides which word lands in which grade. It
  is a build-time input: `shared/tools/generate_wordlists.py` downloads it on demand and it is
  never bundled in the APK. Its terms are mixed — Peter Norvig's contributions are MIT,
  the underlying corpus is LDC-licensed, and its LICENSE.md advises against commercial
  use without a separate LDC licence.

- **[WordNet 3.1](https://wordnet.princeton.edu/)**, Princeton University — the source
  of the definitions shown when a round ends. Its licence permits use, copying,
  modification and distribution for any purpose without fee or royalty, which is
  compatible with the GPL. The 16 MB database is a build-time input downloaded on
  demand by `shared/tools/generate_definitions.py`; only the glosses for words this app can
  show are extracted and shipped.

## Third-party components shipped in the app

These are redistributed inside the APK. All are Apache License 2.0, which is compatible
with GPLv3:

- **AndroidX AppCompat, Preference, Core, Annotation** — Copyright (C) The Android Open
  Source Project
- **AndroidX Fragment, RecyclerView** and other transitive AndroidX libraries —
  Copyright (C) The Android Open Source Project
- **Kotlin standard library** — Copyright (C) JetBrains s.r.o. Pulled in transitively by
  AppCompat; no Kotlin is written here.

JUnit (Eclipse Public License 1.0) is used for tests only and is not shipped.

The Gradle wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`) is
also redistributed here and is Apache-2.0, Copyright (C) Gradle Inc. It is build tooling
rather than part of the app.

A copy of the Apache License 2.0 is at <https://www.apache.org/licenses/LICENSE-2.0>.

## Fonts

Bundled in the app, all under the SIL Open Font License 1.1:

- **Comic Neue** — Copyright The Comic Neue Project Authors
- **Patrick Hand** — Copyright Patrick Wagesreiter
- **Finger Paint** — Copyright Ralph du Carrois
- **Gloria Hallelujah** — Copyright Kimberly Geswein

## Artwork

All artwork is original to this project. `art/new icon/` holds the launcher logo and
`art/new hangman parts/` the robot character sheet; `shared/tools/generate_robot_parts.py` cuts
the sheet into the per-part drawables the game stacks as you lose.
