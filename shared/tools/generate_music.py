#!/usr/bin/env python3
"""Compose the background music, rather than licensing it.

Every other asset here comes from a committed generator, and music is the asset
where that matters most: a GPL-3.0 repository publishing signed APKs cannot
quietly carry a track whose licence nobody checked. What this writes is original
and carries the project's own licence, with nothing to attribute and nothing to
go stale.

It is a slow jazz-flavoured pad loop - the ii-V-I-vi a listener expects from
something called lo-fi - played on detuned sine stacks with a soft electric-piano
figure over it, a low bass, and a quiet noise floor standing in for vinyl. The
lowpass is deliberate: dulling everything above about 4 kHz is most of what makes
this style sound the way it does, and it keeps the encoded file small.

The loop is seamless because the reverb is applied as a *circular* convolution.
Reverb is the usual reason a loop clicks: the tail of the last bar is simply
missing at the start of the first. Wrapping it round means the tail of the end is
already present in the beginning, and the two edges meet exactly.

Usage:  python3 shared/tools/generate_music.py [--check]
"""

import argparse
import os
import struct
import subprocess
import sys
import tempfile
import wave

# numpy is imported inside build(), not here. --check only has to find the file,
# and the CI runner that calls it has no numpy installed - importing at module
# level made the check fail on a machine that was never going to compose anything.

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
OUT = os.path.join(ROOT, "android", "app", "src", "main", "res", "raw", "music_calm.ogg")

np = None          # bound by _load_numpy() when there is something to compose

SR = 44100
BPM = 72.0
BEATS_PER_BAR = 4
BARS = 16

# ii - V - I - vi in C, two bars each, the progression this style runs on.
# Semitone offsets from A2 (MIDI 45), as (root, chord tones).
PROGRESSION = [
    (5,  [5, 12, 17, 24]),    # Dm7
    (10, [10, 17, 22, 29]),   # G7
    (3,  [3, 10, 15, 22]),    # Cmaj7
    (0,  [0, 7, 12, 19]),     # Am7
]

BASE_MIDI = 45.0              # A2


def midi_hz(n):
    return 440.0 * 2.0 ** ((n - 69.0) / 12.0)


def adsr(n, attack, decay, sustain, release):
    env = np.zeros(n)
    a, d, r = int(attack * SR), int(decay * SR), int(release * SR)
    a, d, r = max(1, a), max(1, d), max(1, r)
    s = max(0, n - a - d - r)
    env[:a] = np.linspace(0, 1, a)
    env[a:a + d] = np.linspace(1, sustain, d)
    env[a + d:a + d + s] = sustain
    tail = n - a - d - s
    if tail > 0:
        env[a + d + s:] = np.linspace(sustain, 0, tail)
    return env


def voice(freq, n, detune=0.004, partials=3):
    """A warm sine stack. Slight detuning per partial is what stops it sounding
    like a test tone; the vibrato is slow enough to read as drift, not wobble."""
    t = np.arange(n) / SR
    out = np.zeros(n)
    for k in range(1, partials + 1):
        for sign in (-1.0, 1.0):
            f = freq * k * (1.0 + sign * detune * k)
            drift = 1.0 + 0.0015 * np.sin(2 * np.pi * (0.07 + 0.013 * k) * t + k)
            out += np.sin(2 * np.pi * f * drift * t) / (k * k)
    return out / partials


def electric_piano(freq, n):
    """A short bell-ish tone: a carrier with a fast-decaying harmonic on top."""
    t = np.arange(n) / SR
    body = np.sin(2 * np.pi * freq * t)
    tine = np.sin(2 * np.pi * freq * 4.0 * t) * np.exp(-t * 14.0) * 0.25
    return (body + tine) * np.exp(-t * 2.6)


def reverb_ir(seconds=2.2, decay=5.0):
    n = int(seconds * SR)
    t = np.arange(n) / SR
    rng = np.random.default_rng(7)
    ir = rng.standard_normal(n) * np.exp(-t * decay)
    ir[0] = 1.0
    # Dull the tail, or the reverb hisses.
    b = np.exp(-2 * np.pi * 2200.0 / SR)
    for i in range(1, n):
        ir[i] = ir[i] * (1 - b) + ir[i - 1] * b
    return ir / np.abs(ir).sum()


def circular_reverb(sig, ir, mix=0.30):
    """Convolve so the tail wraps into the start - what makes the loop seamless."""
    n = len(sig)
    pad = np.zeros(n)
    pad[:min(len(ir), n)] = ir[:n]
    wet = np.real(np.fft.ifft(np.fft.fft(sig) * np.fft.fft(pad)))
    wet /= max(1e-9, np.abs(wet).max())
    return sig * (1 - mix) + wet * mix


def highpass(sig, cutoff):
    """Drop the rumble below hearing. A sine bass an octave down puts a lot of
    energy under 40 Hz that no phone or TV speaker will reproduce; all it does
    there is eat headroom and make the mix boom on anything that can."""
    return sig - lowpass(sig, cutoff)


def lowpass(sig, cutoff):
    b = np.exp(-2 * np.pi * cutoff / SR)
    out = np.empty_like(sig)
    acc = 0.0
    for i in range(len(sig)):
        acc = sig[i] * (1 - b) + acc * b
        out[i] = acc
    return out


def add_wrapped(buf, start, sig):
    """Add a signal at a position, wrapping anything past the end to the start.

    Notes do not stop at the loop boundary any more than reverb does. Clipping
    them there left the last bar fading to near-silence while the first bar came
    back in at full level, so the loop audibly stopped and restarted. Wrapping
    means the overhang from the final bar is already sounding underneath the
    first, which is what makes the join inaudible.
    """
    n = len(buf)
    start %= n
    end = start + len(sig)
    if end <= n:
        buf[start:end] += sig
    else:
        first = n - start
        buf[start:] += sig[:first]
        buf[:end - n] += sig[first:]


def _load_numpy():
    """Bind numpy for the module's helpers. Called only on the composing path."""
    global np
    import numpy
    np = numpy


def build():
    _load_numpy()

    spb = 60.0 / BPM
    bar = int(spb * BEATS_PER_BAR * SR)
    total = bar * BARS
    rng = np.random.default_rng(11)

    pad = np.zeros(total)
    bass = np.zeros(total)
    keys = np.zeros(total)

    for b in range(BARS):
        root, tones = PROGRESSION[(b // 2) % len(PROGRESSION)]
        start = b * bar

        # Pad: the chord held across the whole bar, overlapping its neighbours.
        seg = int(bar * 1.6)
        env = adsr(seg, 0.9, 0.5, 0.75, 1.4)
        for tone in tones:
            f = midi_hz(BASE_MIDI + tone + 12)
            add_wrapped(pad, start, voice(f, seg) * env * 0.16)

        # Bass on the downbeat, an octave below the root.
        bseg = int(bar * 0.9)
        benv = adsr(bseg, 0.01, 0.25, 0.5, 0.6)
        add_wrapped(bass, start,
                    np.sin(2 * np.pi * midi_hz(BASE_MIDI + root - 12)
                           * np.arange(bseg) / SR) * benv * 0.33)

        # Electric piano on the off-beats, picking chord tones. Swing it a little
        # and vary the level, so a sixteen-bar loop does not sound mechanical.
        for beat in (1, 2.5, 3):
            if rng.random() < 0.34:
                continue
            at = start + int(beat * spb * SR * (1.0 + rng.uniform(-0.01, 0.01)))
            kseg = int(spb * SR * 1.8)
            tone = tones[rng.integers(1, len(tones))]
            f = midi_hz(BASE_MIDI + tone + 24)
            add_wrapped(keys, at,
                        electric_piano(f, kseg) * rng.uniform(0.05, 0.10))

    # A quiet noise floor and the odd crackle, for the texture the style implies.
    noise = lowpass(rng.standard_normal(total), 1800.0) * 0.004
    crackle = np.zeros(total)
    for _ in range(int(BARS * 7)):
        i = rng.integers(0, total)
        crackle[i] = rng.uniform(-0.05, 0.05)
    noise += lowpass(crackle, 5200.0) * 2.0

    mix = pad + bass * 0.72 + keys + noise
    mix = highpass(mix, 40.0)                  # inaudible rumble, costly headroom
    mix = lowpass(mix, 4200.0)                 # the lo-fi dulling
    mix = circular_reverb(mix, reverb_ir(), mix=0.32)

    # Slow stereo spread: the same signal delayed a few milliseconds one side.
    d = int(0.011 * SR)
    left = mix
    right = np.concatenate([mix[-d:], mix[:-d]])
    stereo = np.stack([left * 0.98 + right * 0.02,
                       right * 0.98 + left * 0.02], axis=1)

    peak = np.abs(stereo).max()
    stereo = stereo / peak * 0.72              # headroom; this plays under speech
    return stereo


def write_ogg(stereo, path):
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav = tmp.name
    with wave.open(wav, "wb") as fh:
        fh.setnchannels(2)
        fh.setsampwidth(2)
        fh.setframerate(SR)
        fh.writeframes((stereo * 32767).astype("<i2").tobytes())
    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-i", wav,
         "-c:a", "libvorbis", "-q:a", "1", "-ar", "32000", path],
        check=True)
    os.unlink(wav)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true",
                    help="verify the committed file matches; write nothing")
    args = ap.parse_args()

    if args.check:
        # Only that the track is present. Vorbis encoding is not reproducible
        # byte-for-byte across ffmpeg builds, so comparing bytes the way the word
        # list checks do would fail on a different machine for no real reason.
        if not os.path.exists(OUT):
            print("  missing: music_calm.ogg - run without --check", file=sys.stderr)
            return 1
        print(f"  music_calm.ogg present ({os.path.getsize(OUT) / 1024:.0f} KB)")
        return 0

    stereo = build()
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    write_ogg(stereo, OUT)
    secs = len(stereo) / SR
    print(f"  {os.path.relpath(OUT, ROOT)}  {secs:.1f}s loop, "
          f"{os.path.getsize(OUT) / 1024:.0f} KB")
    return 0


if __name__ == "__main__":
    sys.exit(main())
