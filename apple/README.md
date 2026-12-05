# Word Study for iPhone, iPad and Apple TV

One SwiftUI codebase, three platforms. Builds and tests run on both the iOS and
tvOS simulators in CI — see [`.github/workflows/apple.yml`](../.github/workflows/apple.yml).

Apple TV is why this exists rather than a wrapper around the web app: no
cross-platform wrapper has a usable Apple TV story.

## Layout

| Path | What it is |
| --- | --- |
| `project.yml` | XcodeGen spec. The `.xcodeproj` is generated, never committed. |
| `Sources/WordStudyKit` | The rules, parsing and loading. No SwiftUI, so it is testable. |
| `Sources/WordStudy` | The SwiftUI screens, shared by both platforms. |
| `Tests/WordStudyKitTests` | 20 tests, run on both simulators in CI. |
| `Resources/` | Generated. Word lists, palettes and artwork, staged at build time. |

A `.pbxproj` is unreviewable, conflicts on every merge, and cannot be maintained
from a machine with no Xcode on it — hence XcodeGen.

Resources are staged by `shared/tools/generate_apple_resources.py` from
`shared/wordlists` and the Android drawables, which is why there is no second
copy of a word list or a theme colour anywhere in this directory.

## Building it yourself

On a Mac with Xcode:

```sh
brew install xcodegen
python3 shared/tools/generate_apple_resources.py
cd apple && xcodegen generate && open WordStudy.xcodeproj
```

Pick the **WordStudy_iOS** or **WordStudy_tvOS** scheme and run.

## Getting it onto real devices

The simulator needs nothing. A real iPad or Apple TV needs a signing identity,
and which one you have decides what is possible:

| Route | Cost | Lasts | Good for |
| --- | --- | --- | --- |
| Simulator | free | — | Development only |
| Free personal team | free | **7 days**, then it stops opening | Trying it on your own iPad |
| Apple Developer Program → TestFlight | $99/yr | 90 days per build, 100 testers | **Family on other people's devices** |
| Apple Developer Program → App Store | $99/yr | permanent | Public release |

For a TV at someone else's house, TestFlight is the realistic answer: they
install Apple's TestFlight app, accept an invitation, and the app appears. A
free personal team will not do — it expires weekly and needs a Mac in the room.

### The licence question

This app is GPL-3.0-or-later, and the App Store's terms conflict with the GPL:
GPL §6 forbids adding restrictions, while Apple's EULA limits users to devices
they own and forbids redistribution. VLC was removed from the App Store in 2011
over exactly this.

It is not a problem here, because **the conflict binds licensees, not the
copyright holder**. hakarune wrote all of this, and nothing GPL-licensed is
bundled — WordNet is permissive, 12dicts and Dolch are public domain, AndroidX
is Apache-2.0, the fonts are OFL. The copyright holder can therefore also
distribute it under Apple's terms, keeping GPL-3.0 on the public source. That is
ordinary dual licensing, not a loophole. (Not legal advice.)

TestFlight distribution to family is further from the problem than the App
Store is, since nothing is being published.

## What is not done yet

- **No music.** The loop is an Ogg Vorbis file, which AVFoundation does not
  decode; it needs converting to `.m4a` for this target.
- **No text-to-speech.** `AVSpeechSynthesizer` is the equivalent of the Android
  and web speech, and is not wired up.
- **No list import.** The shared lists all work; importing your own CSV does not.
- **No frame scaling check on a real TV.** The scene geometry matches the other
  platforms arithmetically, but overscan has not been tested on hardware.
