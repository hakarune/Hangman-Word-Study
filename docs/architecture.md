# How this is put together

## One repository, several implementations

The app is a word-study tool with a hangman mode and flash cards, aimed at phones,
tablets, TVs, e-readers and eventually browsers and Apple hardware.

There is no shared runtime, and that is deliberate. The genuinely common part — the
rules of hangman — is about 150 lines. The other ninety-odd percent of each platform
is its own UI, and the targets here disagree about UI more than almost any set could:

| Target | Why it cannot share a UI layer |
| --- | --- |
| Android TV | D-pad focus, ten-foot type |
| E-ink readers | no animation, pure black and white, slow redraw |
| ESP32 e-ink | a few hundred KB of RAM, no runtime at all |
| Apple TV | Swift only; no cross-platform framework targets tvOS |
| Browser | DOM, no native widget set |

A framework that spans the first four does not exist, and the ones that span two or
three (Flutter, Compose Multiplatform) are actively poor on e-ink and on D-pad focus —
the two hardest targets, which the Android app already handles well. Adopting one
would trade the hard-won behaviour for convenience in the easy cases.

## What is shared instead

**The data.** `shared/wordlists/` holds every word list and definition, and every
platform reads those files. They are plain text with no framework attached. Adding a
word is one edit.

**The generators.** `shared/tools/` produces the data and verifies it with `--check`
in CI, so the committed files can never drift from the rules that made them.

**The artwork.** `art/` holds the character sheet and the logo; the Android drawables
are cut from it by a tool rather than drawn twice.

## Why the word data is not duplicated into Android

Android resources normally live in `app/src/main/res/raw/`. Copying the lists there
would mean two copies to keep in step, and they would drift. Instead
`android/app/build.gradle` registers a `syncSharedWordlists` task that copies
`shared/wordlists/` into a generated resource directory before each build, and adds
that directory to the resource source set. One file on disk; the build does the rest.
