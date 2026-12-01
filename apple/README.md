# apple

**Status: not started.**

One SwiftUI codebase can target iOS, iPadOS and tvOS, which covers three of the
platforms on the list. tvOS is the reason this cannot be folded into the web target:
no cross-platform framework ships a usable Apple TV story.

Should read `shared/wordlists/` by adding the directory as a bundle resource, so the
word data stays in one place.

Worth knowing before starting: the app is GPLv3, and the App Store's terms have a
long-standing conflict with GPL distribution. F-Droid and direct installs are
unaffected; the App Store may require a different arrangement.
