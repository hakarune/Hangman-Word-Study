# web

**Status: not started.**

The browser is the one runtime that reaches everything, so this is the highest-value
target after Android. A plain PWA would cover desktop Linux (installable, or wrapped
with Tauri for `.deb`/`.rpm`), and could be wrapped with Capacitor for the stores.

It should read `shared/wordlists/` directly — the `.dat` format is plain text and
needs no conversion.

Not a port of the Android code. The game rules are about 150 lines; reimplementing
them is far cheaper than bridging a shared runtime, and the result behaves like a web
app instead of like an Android app in a box.
