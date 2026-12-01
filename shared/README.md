# shared

Everything that is not specific to one platform.

## `wordlists/`

The word data, and the only copy of it. Every platform reads these files rather
than keeping its own, so adding a word or fixing a definition happens once.

| File | What it is |
| --- | --- |
| `wordlist.dat` | the full dictionary, 40,845 entries |
| `wordlist_<grade>.dat` | sight words, beginner, elementary, middle, high, college |
| `category_<topic>.dat` | thirteen themed lists |
| `definitions.dat` | `word<TAB>definition`, 6,111 entries from WordNet |

Android does not copy these into its resource tree. `android/app/build.gradle`
registers a `syncSharedWordlists` task that pulls them into a generated resource
directory at build time, so there is one file on disk and no chance of the two
drifting apart.

## `tools/`

The generators that produce the files above, plus the signing helper. Each takes
`--check`, which verifies the committed output still matches what the tool produces;
CI runs all three, so a hand-edited `.dat` fails the build.

Two of them download a build-time input that is deliberately not committed — a
frequency ranking and the WordNet database. Both are large, both have terms that do
not belong in a GPLv3 repository, and neither ships in any build. See `CREDITS.md`.
