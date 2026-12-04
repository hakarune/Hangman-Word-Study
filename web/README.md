# Word Study on the web

A progressive web app: installable, works offline, no build step. Plain ES
modules, no framework and no bundler, so the only tooling it needs is a static
file server.

**Live:** https://hakarune.github.io/Hangman-Word-Study/

## What is generated and what is written

Nothing in `data/` or `assets/` is committed. `shared/tools/generate_web_data.py`
builds both from the same files the Android app uses:

| Output | Source |
| --- | --- |
| `data/words/*.json` | `shared/wordlists/*.dat` |
| `data/defs/*.json` | `shared/wordlists/definitions.dat`, sharded by first letter |
| `data/themes.json` | the Android `values/themes*.xml` palettes |
| `assets/*.webp` | the Android theme artwork |
| `assets/music_calm.ogg` | the generated music loop |

That is the point of the shared directory: a word fixed once is fixed for both
platforms, and a theme colour changed in the Android XML reaches the web app on
the next deploy. There is no second copy to forget.

Definitions are sharded because the whole file is 2 MB and a round needs one
word's meaning. A shard averages 80 KB and is cached after first use.

## Running it locally

```sh
python3 shared/tools/generate_web_data.py
cd web && python3 -m http.server 8000
```

Then open http://localhost:8000. A service worker needs `localhost` or HTTPS;
opening `index.html` as a `file://` URL will not work.

## Tests

```sh
cd web && npm install && npm test
```

`game.test.mjs` covers the rules with no dependencies. `app.test.mjs` boots the
whole app in jsdom - it builds the keyboard, plays a guess, switches theme and
opens the flash cards - which is as close to running it as can be managed
without a browser. Both run in CI before anything is deployed.

## Installing

Chrome, Edge and Android offer "Install". On an iPhone or iPad it is Safari's
Share menu, "Add to Home Screen" - that gives a standalone icon with no App
Store and no developer account, which is why this is the shortest route onto
iOS.

## What it does not do yet

- No robot figure. The gallows and figure are drawn as SVG; the Android robot
  parts are VectorDrawable XML and the artwork is being redrawn anyway.
- Flash card decks are not separately selectable; cards come from the lists
  chosen for the game.
- Imported lists live in `localStorage`, so they are per browser and are lost if
  site data is cleared. Export them if they matter.
