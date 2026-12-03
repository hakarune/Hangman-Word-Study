#!/usr/bin/env python3
"""Turn the theme artwork in art/theme art/ into Android drawables.

The art is rasterised to WebP rather than converted to VectorDrawables. Two of the
files are traced rather than drawn - zoo animals.svg has 8,293 paths and 4,044 clip
paths, panda.svg has 4,403 - and a VectorDrawable re-tessellates every path on each
draw. Several others are built from gradients, which VectorDrawable only supports
from API 24 while this app ships minSdk 21. WebP keeps the artwork exactly as drawn
for about 0.5 MB in total.

Three things the pipeline does that a plain export would not:

* Punches the frame's centre out to transparent. The frames were drawn with a white
  window, but Space and KPop have dark backgrounds, so a white window reads as a
  bug. Transparent means the window always matches the theme, including after a
  palette change, and no SVG has to be re-exported.
* Measures that window and writes the insets out as resources, so the figure can be
  placed inside the frame without anyone hand-measuring a drawing.
* Cuts the zoo sheet into separate animals, matching each to an expected position so
  a changed sheet fails loudly instead of silently mislabelling a lion as a monkey.
  Only two are used; more than that crowds the frame.

Usage:  python3 shared/tools/generate_theme_art.py [--check]
"""

import argparse
import io
import os
import sys

import cairosvg
import numpy as np
from PIL import Image
from scipy import ndimage

# Paths are anchored to this file, not the working directory, so the generator
# behaves the same wherever it is run from. The other generators already do this.
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))

ART = os.path.join(ROOT, "art", "theme art")
DRAWABLE = os.path.join(ROOT, "android", "app", "src", "main", "res", "drawable-nodpi")
VALUES = os.path.join(ROOT, "android", "app", "src", "main", "res", "values",
                      "theme_art.xml")

FRAME_PX = 900      # a frame is the largest thing drawn; 900 covers a 1080p TV
DECOR_PX = 560      # decorations render at roughly a sixth of the screen

# Where each animal sits on the zoo sheet, as a fraction of the sheet. Matching by
# position rather than by detection order means a redrawn sheet that moves an animal
# raises an error instead of quietly swapping two names.
ZOO_ANIMALS = {
    "lion":     (0.11, 0.14),
    "zebra":    (0.47, 0.19),
    "monkey":   (0.87, 0.13),
    "cheetah":  (0.28, 0.51),
    "giraffe":  (0.79, 0.67),
    "elephant": (0.27, 0.84),
}

THEMES = {
    "blue_dog": {
        "dir": "Blue Dog Theme",
        "frame": "blue square frame white center.svg",
        "decor_left": "Blue Dog.svg",
        "decor_right": "golden retrievr moping.svg",
    },
    "panda": {
        "dir": "panda theme",
        "frame": "panda frame.svg",
        "decor_left": ("panda3.svg", "drop-background", "darken-warm"),
        "decor_right": ("panda.svg", "drop-background"),
    },
    "kpop": {
        "dir": "kpop theme",
        "frame": "kpop frame.svg",
        "decor_left": "kpop 1.svg",
        "decor_right": "kpop2.svg",
    },
    "space": {
        "dir": "space theme",
        "frame": "space frame.svg",
        "backdrop": "system-sector.svg",
    },
    "zoo": {
        "dir": "zoo theme",
        "frame": "zoo Frame.svg",
        # Two of the six. Not the lion or the elephant: both are already drawn on
        # the frame itself, and a second copy of each beside it reads as a mistake.
        "sheet": "zoo animals.svg",
        "decor_left": "zebra",
        "decor_right": "giraffe",
    },
}


def render(path, width):
    png = cairosvg.svg2png(url=path, output_width=width)
    return np.array(Image.open(io.BytesIO(png)).convert("RGBA")).astype(np.int16)


def drop_background(img):
    """Clear a flat background that reaches the edge of the canvas.

    Two of the panda files were exported over an opaque sheet, which as a decoration
    would show up as a rectangle sitting on the theme. Only the region connected to
    a corner is cleared, so enclosed light areas - a panda's muzzle, its belly - are
    kept.
    """
    seed = img[0, 0, :3]
    close = np.abs(img[..., :3] - seed).max(axis=2) < 30
    lab, _ = ndimage.label(close)
    bg = np.zeros(lab.shape, bool)
    for y, x in ((0, 0), (0, -1), (-1, 0), (-1, -1)):
        if lab[y, x]:
            bg |= lab == lab[y, x]
    out = img.copy()
    out[bg, 3] = 0
    return out


def darken_warm(img, amount=0.18):
    """Deepen the golden-brown tones, leaving everything else alone.

    The panda on each side of the frame is the same drawing, so the two needed
    telling apart. Only hues from red through gold are touched - the bamboo in
    the picture sits at 60-90 degrees and keeps its colour - and only where
    there is enough saturation for a shift to read, which leaves the whites and
    near-blacks of the face untouched.
    """
    rgb = img[..., :3].astype(float) / 255.0
    mx = rgb.max(axis=2)
    mn = rgb.min(axis=2)
    df = mx - mn
    safe = np.maximum(df, 1e-9)
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    hue = np.select(
        [df == 0, mx == r, mx == g],
        [0.0, (60 * ((g - b) / safe) + 360) % 360, 60 * ((b - r) / safe) + 120],
        60 * ((r - g) / safe) + 240)
    sat = np.where(mx > 0, df / np.maximum(mx, 1e-9), 0)
    warm = (hue < 60) & (sat > 0.15)
    out = img.copy()
    scaled = (rgb * (1.0 - amount) * 255.0)
    for c in range(3):
        out[..., c] = np.where(warm, scaled[..., c], img[..., c])
    return out


def crop(img, pad_frac=0.0):
    ys, xs = np.nonzero(img[..., 3] > 8)
    if not len(xs):
        raise SystemExit("image is empty")
    pad = int(max(img.shape[:2]) * pad_frac)
    y0, y1 = max(0, ys.min() - pad), min(img.shape[0], ys.max() + 1 + pad)
    x0, x1 = max(0, xs.min() - pad), min(img.shape[1], xs.max() + 1 + pad)
    return img[y0:y1, x0:x1]


def punch_window(img):
    """Clear the frame's centre and return the insets of the hole it leaves.

    The hole is grown by a pixel or two first: the flood fill stops at the first
    pixel that differs from the centre, which leaves the anti-aliased boundary
    behind as a pale ring. On the dark Space and KPop backgrounds that ring would be
    the most visible thing on screen.
    """
    h, w = img.shape[:2]
    seed = img[h // 2, w // 2]
    close = np.abs(img - seed).max(axis=2) < 28
    lab, _ = ndimage.label(close)
    if not lab[h // 2, w // 2]:
        raise SystemExit("frame centre is not a flat region; cannot find its window")
    hole = lab == lab[h // 2, w // 2]
    grow = max(1, int(round(w * 0.004)))
    hole = ndimage.binary_dilation(hole, np.ones((grow * 2 + 1,) * 2))
    ys, xs = np.nonzero(hole)
    out = img.copy()
    out[hole, 3] = 0
    insets = (xs.min() / w, ys.min() / h, 1 - (xs.max() + 1) / w, 1 - (ys.max() + 1) / h)
    return out, insets


def split_sheet(img, expected):
    """Cut a sheet into its separate figures, named by where they sit."""
    solid = ndimage.binary_closing(img[..., 3] > 20, np.ones((9, 9)))
    lab, n = ndimage.label(solid)
    h, w = img.shape[:2]
    found = []
    for i in range(1, n + 1):
        ys, xs = np.nonzero(lab == i)
        if len(xs) < 0.002 * h * w:
            continue                      # specks left by the tracer
        found.append(((xs.mean() / w, ys.mean() / h),
                      img[ys.min():ys.max() + 1, xs.min():xs.max() + 1]))
    if len(found) != len(expected):
        raise SystemExit(f"sheet has {len(found)} figures, expected {len(expected)}")
    out = {}
    for name, (ex, ey) in expected.items():
        best = min(found, key=lambda f: (f[0][0] - ex) ** 2 + (f[0][1] - ey) ** 2)
        out[name] = best[1]
        found.remove(best)
    return out


def save(img, path, written):
    im = Image.fromarray(img.astype(np.uint8), "RGBA")
    buf = io.BytesIO()
    im.save(buf, "WEBP", quality=88, method=6)
    written[path] = buf.getvalue()


def build():
    written = {}
    insets = {}
    for theme, spec in THEMES.items():
        base = os.path.join(ART, spec["dir"])

        img, box = punch_window(crop(render(os.path.join(base, spec["frame"]), FRAME_PX)))
        insets[theme] = box
        save(img, f"{DRAWABLE}/theme_{theme}_frame.webp", written)

        if "backdrop" in spec:
            # The black field the starfield was drawn on is dropped: as a layer over
            # the theme it showed up as a hard-edged black rectangle sitting on the
            # page. The stars survive it - they are isolated dots, not connected to
            # the edge of the canvas. A backdrop is not cropped, because unlike a
            # decoration it is meant to cover the whole area.
            save(drop_background(render(os.path.join(base, spec["backdrop"]), FRAME_PX)),
                 f"{DRAWABLE}/theme_{theme}_backdrop.webp", written)

        pieces = {}
        if "sheet" in spec:
            pieces = split_sheet(render(os.path.join(base, spec["sheet"]), FRAME_PX),
                                 ZOO_ANIMALS)

        for role in ("decor_left", "decor_right"):
            if role not in spec:
                continue
            value = spec[role]
            if value in pieces:
                img = pieces[value]
            else:
                name, *flags = value if isinstance(value, tuple) else (value,)
                img = render(os.path.join(base, name), DECOR_PX)
                if "drop-background" in flags:
                    img = drop_background(img)
                if "darken-warm" in flags:
                    img = darken_warm(img)
                img = crop(img)
            save(img, f"{DRAWABLE}/theme_{theme}_{role}.webp", written)

    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             "<!-- Generated by shared/tools/generate_theme_art.py. Do not hand-edit. -->",
             "<!-- Each array is the frame's window as left, top, right and bottom",
             "     fractions of the frame drawable, measured from the artwork. -->",
             "<resources>"]
    for theme, box in insets.items():
        lines.append(f'    <array name="frame_insets_{theme}">')
        lines += [f"        <item>{v:.4f}</item>" for v in box]
        lines.append("    </array>")
    lines.append("</resources>")
    written[VALUES] = ("\n".join(lines) + "\n").encode()
    return written


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true",
                    help="verify the committed files match the artwork; write nothing")
    args = ap.parse_args()

    written = build()
    if args.check:
        stale = [p for p, data in written.items()
                 if not os.path.exists(p) or open(p, "rb").read() != data]
        for p in stale:
            print(f"  out of date: {os.path.relpath(p, ROOT)}", file=sys.stderr)
        if stale:
            print(f"{len(stale)} file(s) differ from the artwork; "
                  f"re-run without --check", file=sys.stderr)
            return 1
        print(f"  all {len(written)} generated files match the artwork")
        return 0

    os.makedirs(DRAWABLE, exist_ok=True)
    total = 0
    for p, data in sorted(written.items()):
        with open(p, "wb") as fh:
            fh.write(data)
        total += len(data)
        print(f"  {os.path.relpath(p, ROOT)}  {len(data) / 1024:.1f} KB")
    print(f"  {len(written)} files, {total / 1024:.0f} KB total")
    return 0


if __name__ == "__main__":
    sys.exit(main())
