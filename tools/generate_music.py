#!/usr/bin/env python3
"""Regenerate the launcher's 3 built-in ambient music loops.

The WAV files are not committed to git (see .gitignore), so run this once
after cloning, before building, or the built-in tracks will be silent
(custom music and everything else still work without them):

    python3 tools/generate_music.py

Writes 16-second, 22050 Hz, mono 16-bit WAV loops to
app/src/main/res/raw/. All audio is synthesized here — no samples,
no copyrighted material. Optional argument: output directory.
"""
import math
import os
import struct
import sys
import wave

SAMPLE_RATE = 22050
DURATION = 16.0  # seconds; tremolo periods below divide this, so loops seam

# name -> (chord frequencies in Hz, tremolo Hz)
TRACKS = {
    "track_xbox": ([110.00, 164.81, 220.00, 277.18], 0.125),     # A major pad
    "track_midnight": ([98.00, 146.83, 196.00, 246.94], 0.0625),  # G major pad
    "track_neon": ([130.81, 196.00, 261.63, 329.63], 0.25),     # C major pad
}


def render(freqs, tremolo_hz):
    frames = int(SAMPLE_RATE * DURATION)
    out = bytearray()
    for i in range(frames):
        t = i / SAMPLE_RATE
        # Slow swell that returns to its start value at the loop point.
        swell = 0.75 + 0.25 * math.sin(2 * math.pi * tremolo_hz * t)
        sample = 0.0
        for j, f in enumerate(freqs):
            # Slight detune per voice for warmth; keep it subtle.
            sample += math.sin(2 * math.pi * f * t) / (j + 2)
            sample += 0.3 * math.sin(2 * math.pi * f * 2 * t) / (j + 2)
        value = max(-1.0, min(1.0, sample * swell * 0.35))
        out += struct.pack("<h", int(value * 32767))
    return bytes(out)


def main():
    if len(sys.argv) > 1:
        out_dir = sys.argv[1]
    else:
        root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
        out_dir = os.path.join(root, "app", "src", "main", "res", "raw")
    os.makedirs(out_dir, exist_ok=True)
    for name, (freqs, tremolo) in TRACKS.items():
        path = os.path.join(out_dir, name + ".wav")
        with wave.open(path, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(SAMPLE_RATE)
            w.writeframes(render(freqs, tremolo))
        print("wrote", path)


if __name__ == "__main__":
    main()
