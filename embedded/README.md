# embedded

**Status: not started.**

For ESP32-class e-ink hardware such as the XtEInk X4. This is firmware, not an app:
a few hundred kilobytes of RAM, no filesystem worth the name, no runtime.

C++ with ESP-IDF or Arduino is the realistic choice. MicroPython is possible but the
word data would not fit alongside it comfortably.

The full dictionary is 382 KB and `definitions.dat` is 348 KB, so neither fits. A
build step should flatten one or two chosen lists into a packed header file. The
graded and themed lists are small enough: the largest theme is 173 words.

Of everything on the list this shares the least with the rest — the game rules are
trivial to restate, and nothing else transfers.
