#!/usr/bin/env python3
"""Cut the robot character sheet into one Android VectorDrawable per body part.

The source art is a single flattened SVG path containing every part laid out on a
sheet. Nothing in it is named or grouped, so the parts are separated geometrically:
the sheet is rasterised, connected components of ink are labelled, and each subpath
is assigned to the component its own coordinates fall inside. Bounding boxes alone
are not enough - several parts overlap in bbox while never touching.

Two parts arrive with another part attached: the arms end in hands and the legs end
in boots, both as one unbroken outline. Those are clipped (VectorDrawable supports
<clip-path>) at the wrist and ankle, and the standalone hand and boot spares from
the sheet are laid over the cut so the join never shows. That is what lets "hands"
and "feet" be their own steps in the guess-count tiers.

Inputs   art/new hangman parts/e-ink parts.svg
Outputs  android/app/src/main/res/drawable/robot_*.xml

Usage:   python3 shared/tools/generate_robot_parts.py [--check]
         --check regenerates into a temporary directory and reports whether the
         committed drawables still match, writing nothing.
"""

import argparse
import io
import os
import re
import shutil
import sys
import tempfile
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))   # repo root
SRC = os.path.join(ROOT, "art", "new hangman parts", "e-ink parts.svg")
DST = os.path.join(ROOT, "android", "app", "src", "main", "res", "drawable")

# Viewport every part shares, in the source art's own coordinates. Keeping the
# sheet's coordinates means the figure stays correctly proportioned without any
# hand-invented layout; only the spares below get moved.
VIEW = (455, 0, 425, 900)
WRIST, ANKLE = 500, 790
# The head outline includes its own ear bumps, so the ears cannot be their own
# reveal step until they are cut off it. Same treatment as wrists and ankles:
# clip the head to this x-range, then lay the sheet's ear spares over the join.
HEAD_X = (523, 782)

# name -> (contact-sheet component ids, centre x, centre y, width)
# Parts with no placement keep their source position.
IN_PLACE = {
    "head": ([1], "x"), "body": ([31], None),
    "arm_l": ([30], WRIST), "arm_r": ([32], WRIST),
    "leg_l": ([46], ANKLE), "leg_r": ([47], ANKLE),
}
SPARES = {
    "hand_l": ([48], 516, 540, 105), "hand_r": ([50], 806, 540, 105),
    "foot_l": ([51], 574, 828, 125), "foot_r": ([53], 778, 828, 125),
    "eye_l": ([2, 3], 600, 170, 95), "eye_r": ([4, 5], 700, 170, 95),
    "nose": ([15], 648, 215, 52), "mouth": ([25], 648, 258, 100),
    "ear_l": ([36], 516, 182, 52), "ear_r": ([37], 789, 182, 52),
    # alternate faces: X eyes for a loss, a smile for a win
    "eye_dead_l": ([19, 20], 600, 170, 95), "eye_dead_r": ([21, 22], 700, 170, 95),
    "mouth_smile": ([28], 648, 258, 100), "mouth_frown": ([26], 648, 262, 100),
}


def load_sheet():
    """Return (subpaths, component->subpath indices, component->bbox)."""
    import numpy as np
    import cairosvg
    from PIL import Image
    from scipy import ndimage

    root = ET.parse(SRC).getroot()
    path = [e for e in root.iter() if e.tag.endswith("path")][0]
    subs = re.findall(r"[Mm][^Mm]*", path.get("d"))
    num = re.compile(r"-?\d+\.?\d*")

    png = cairosvg.svg2png(url=SRC, output_width=1342, output_height=894,
                           background_color="white")
    ink = np.array(Image.open(io.BytesIO(png)).convert("L")) < 160
    # Dilate before labelling so an outline and the detail inside it count as one
    # part rather than several.
    lab, _ = ndimage.label(ndimage.binary_dilation(ink, iterations=3))

    groups, boxes = {}, {}
    for si, s in enumerate(subs):
        v = [float(x) for x in num.findall(s)]
        xs, ys = np.array(v[0::2]), np.array(v[1::2])
        m = min(len(xs), len(ys))
        if m == 0:
            continue
        votes = lab[np.clip(ys[:m].astype(int), 0, 893),
                    np.clip(xs[:m].astype(int), 0, 1341)]
        votes = votes[votes > 0]
        if not len(votes):
            continue
        groups.setdefault(int(np.bincount(votes).argmax()), []).append(si)

    for c, idxs in groups.items():
        xs, ys = [], []
        for i in idxs:
            v = [float(x) for x in num.findall(subs[i])]
            xs += v[0::2]
            ys += v[1::2]
        boxes[c] = (min(xs), min(ys), max(xs), max(ys))
    return subs, groups, boxes


def build(outdir):
    subs, groups, boxes = load_sheet()
    # Stable ordering: the contact-sheet numbering the ids above refer to.
    order = sorted(boxes, key=lambda c: (boxes[c][1] // 70, boxes[c][0]))
    idx = {k: c for k, c in enumerate(order)}

    def path_of(ids):
        return "".join(subs[i] for n in ids for i in groups[idx[n]])

    def bbox(ids):
        xs, ys = [], []
        for n in ids:
            x0, y0, x1, y1 = boxes[idx[n]]
            xs += [x0, x1]
            ys += [y0, y1]
        return min(xs), min(ys), max(xs), max(ys)

    spec = {}
    for name, (ids, clip) in IN_PLACE.items():
        spec[name] = (ids, 0.0, 0.0, 1.0, clip)
    for name, (ids, cx, cy, w) in SPARES.items():
        x0, y0, x1, y1 = bbox(ids)
        s = w / (x1 - x0)
        spec[name] = (ids, cx - (x0 + (x1 - x0) / 2) * s,
                      cy - (y0 + (y1 - y0) / 2) * s, s, None)

    vx, vy, vw, vh = VIEW
    for name, (ids, dx, dy, s, clip) in sorted(spec.items()):
        x0, y0, x1, y1 = bbox(ids)
        clip_el = ""
        if clip == "x":
            clip_el = ('        <clip-path android:pathData="'
                       f'M{HEAD_X[0]},{y0 - 30}H{HEAD_X[1]}V{y1 + 30}H{HEAD_X[0]}Z" />\n')
        elif clip:
            clip_el = ('        <clip-path android:pathData="'
                       f'M{x0 - 30},{y0 - 30}H{x1 + 30}V{clip}H{x0 - 30}Z" />\n')
        xml = (
            "<!-- Generated by shared/tools/generate_robot_parts.py from\n"
            "     art/new hangman parts/e-ink parts.svg. Do not hand-edit. -->\n"
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            f'    android:width="{vw // 2}dp"\n    android:height="{vh // 2}dp"\n'
            f'    android:viewportWidth="{vw}"\n    android:viewportHeight="{vh}">\n'
            f'    <group\n        android:translateX="{dx - vx:.2f}"\n'
            f'        android:translateY="{dy - vy:.2f}"\n'
            f'        android:scaleX="{s:.5f}"\n        android:scaleY="{s:.5f}">\n'
            f"{clip_el}"
            '        <path\n            android:fillColor="#FF000000"\n'
            '            android:fillType="evenOdd"\n'
            f'            android:pathData="{path_of(ids)}" />\n'
            "    </group>\n</vector>\n")
        open(os.path.join(outdir, f"robot_{name}.xml"), "w").write(xml)
    return sorted(spec)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true",
                    help="verify the committed drawables match; write nothing")
    args = ap.parse_args()

    if args.check:
        tmp = tempfile.mkdtemp()
        try:
            names = build(tmp)
            stale = []
            for n in names:
                f = f"robot_{n}.xml"
                a = os.path.join(tmp, f)
                b = os.path.join(DST, f)
                if not os.path.exists(b) or open(a).read() != open(b).read():
                    stale.append(f)
            if stale:
                print("STALE: " + ", ".join(stale), file=sys.stderr)
                return 1
            print(f"  {len(names)} robot drawables are current")
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
        return 0

    names = build(DST)
    print(f"  wrote {len(names)} drawables to android/app/src/main/res/drawable/robot_*.xml")
    return 0


if __name__ == "__main__":
    sys.exit(main())
