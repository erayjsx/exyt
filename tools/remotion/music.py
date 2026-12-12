"""Original 120 BPM instrumental, 20 bars at two seconds per bar."""

import wave
from pathlib import Path

import numpy as np

RATE = 48000
DURATION = 40
BEAT = 0.5
ROOT = Path(__file__).resolve().parent
rng = np.random.default_rng(786)
bus = np.zeros((DURATION * RATE, 2), dtype=np.float64)


def mix(at, signal, pan=0.0):
    offset = round(at * RATE)
    segment = bus[offset : offset + len(signal)]
    segment += signal[: len(segment), None] * np.sqrt([1 - pan, 1 + pan])


def tone(at, pitch, level, length, pan=0.0, bass=False):
    """Detuned, damped tines with a very short hammer transient."""
    t = np.arange(int((length + 0.56) * RATE)) / RATE
    f = 440 * 2 ** ((pitch - 69) / 12)
    phase = 2 * np.pi * f * t + 0.009 * np.sin(2 * np.pi * t * 4.7)
    envelope = (1 - np.exp(-t / 0.009)) * np.exp(-t * (0.58 if bass else 0.82))
    envelope *= np.exp(-np.maximum(t - length, 0) * 15)
    body = 0.72 * np.sin(phase) + 0.28 * np.sin(phase * 1.0013)
    if bass:
        body += 0.39 * np.sin(phase * 2) * np.exp(-t * 2) + 0.16 * np.sin(
            phase * 3
        ) * np.exp(-t * 3)
    else:
        body += 0.28 * np.sin(phase * 2.002) * np.exp(-t * 2.5)
        body += 0.17 * np.sin(phase * 3.008) * np.exp(-t * 4.1)
        body += 0.21 * np.sin(phase * 4.015) * np.exp(-t * 12)
        body += 0.075 * np.sin(phase * 6.92) * np.exp(-t * 33)
    mix(at, level * body * envelope, pan)


def brush(at, volume, pan, rim=False):
    t = np.arange(int(0.24 * RATE)) / RATE
    noise = rng.standard_normal(len(t))
    soft = np.convolve(noise, np.ones(9) / 9, mode="same")
    if rim:
        wavelet = (
            soft * 0.6
            + 0.16 * np.sin(2 * np.pi * 395 * t)
            + 0.13 * np.sin(2 * np.pi * 736 * t)
        )
    else:
        wavelet = np.diff(soft, prepend=0)
    mix(
        at,
        volume * wavelet * (1 - np.exp(-t / 0.002)) * np.exp(-t * (34 if rim else 21)),
        pan,
    )


def kick(at):
    t = np.arange(int(0.38 * RATE)) / RATE
    wavelet = np.sin(2 * np.pi * (54 * t + 1.4 * (1 - np.exp(-t * 40))))
    mix(at, 0.205 * wavelet * (1 - np.exp(-t / 0.004)) * np.exp(-t * 12))


# Root plus spread voicing. The bridge opens out under the four sale sizes.
chords = {
    "F": (29, [53, 57, 64, 67]),
    "E": (28, [52, 55, 60, 64]),
    "D": (38, [53, 57, 60, 64]),
    "G": (31, [53, 57, 60, 62]),
    "C": (36, [52, 55, 59, 62]),
    "A": (33, [52, 55, 60, 64]),
    "B": (34, [53, 57, 62, 65]),
    "H": (31, [53, 59, 62, 69]),
}
bars = "F A E G F A D G E A F G D H F A E D G C".split()
assert len(bars) * 4 * BEAT == DURATION


def hat(at, gain, pan, open_hat=False):
    t = np.arange(round(0.18 * RATE)) / RATE
    noise = rng.standard_normal(len(t))
    high = np.diff(noise, prepend=0) * 0.45
    mix(at, gain * high * np.exp(-t * (24 if open_hat else 72)), pan)


def accent(at):
    # A reversed brush resolves on the camera move.
    t = np.arange(round(0.32 * RATE)) / RATE
    n = rng.standard_normal(len(t))
    airy = np.convolve(n, np.ones(7) / 7, mode="same") - np.convolve(
        n, np.ones(34) / 34, mode="same"
    )
    mix(
        at - 0.32, 0.058 * airy * (t / 0.32) ** 2 * np.minimum(1, (0.32 - t) * 55), 0.32
    )


# Camera accents follow the cut independently of the music tempo.
for cut in [3.6, 8, 12, 16, 21.6, 26.4, 32.8, 37.6]:
    accent(cut)

for bar, name in enumerate(bars):
    at = bar * 4 * BEAT
    root, voicing = chords[name]
    full = bar not in (4, 10, 15, 19)
    # Syncopated off-beat electric keys and a short octave bass line.
    for pos, gain, dur in (
        [(0, 0.058, 1.2)]
        if not full
        else [(0, 0.046, 0.28), (1.5, 0.041, 0.17), (2.5, 0.04, 0.3)]
    ):
        for k, n in enumerate(voicing):
            tone(at + BEAT * pos + 0.008 * k, n, gain, dur, (k - 1.5) * 0.28)
    pattern = (
        [(0, 0, 0.6), (1.5, 12, 0.23), (2.5, 7, 0.19), (3.5, 12, 0.12)]
        if full
        else [(0, 0, 0.92)]
    )
    for pos, interval, dur in pattern:
        tone(
            at + BEAT * pos + 0.032,
            root + interval,
            0.118 if not interval else 0.084,
            dur,
            -0.04,
            True,
        )
    if bar < 19:
        for pos in [0, 1, 2, 3] if full else [0, 2]:
            kick(at + pos * BEAT)
        for pos in (1, 3):
            brush(at + BEAT * pos + 0.011, 0.19 if full else 0.08, -0.17, True)
        for pos in (0.5, 1.5, 2.5, 3.5):
            hat(at + BEAT * pos, 0.055 if full else 0.019, 0.22, pos == 3.5)
        if full and bar % 2:
            hat(at + BEAT * 3.75, 0.027, -0.27)
    if bar in (1, 3, 5, 8, 11, 13, 16, 18):
        for pos, degree in [(0.5, 1), (1.25, 2), (2.5, 3), (3, 2)]:
            tone(at + pos * BEAT, voicing[degree] + 12, 0.045, 0.19, 0.23)
    if bar == 19:
        tone(at + 0.025, 72, 0.06, 1.15)

# Stereo early reflections and a diffuse room tail.
dry = bus.copy()
for delay, vol in [
    (0.031, 0.083),
    (0.057, 0.07),
    (0.143, 0.049),
    (0.375, 0.058),
    (0.750, 0.032),
]:
    n = round(delay * RATE)
    bus[n:] += dry[:-n, ::-1] * vol
for ch in (0, 1):
    n = RATE * 2
    ir = rng.normal(size=n) * np.exp(-np.arange(n) / (RATE * 0.37))
    ir[:1600] = 0
    ir = np.convolve(ir, np.ones(14) / 14, mode="same")
    ir *= 0.15 / np.linalg.norm(ir)
    size = 1 << (len(bus) + n - 1).bit_length()
    bus[:, ch] += np.fft.irfft(
        np.fft.rfft(dry[:, ch], size) * np.fft.rfft(ir, size), size
    )[: len(bus)]

# The notification arrives as the Android shade opens. Leave space for it.
t = np.arange(len(bus)) / RATE
bus *= (1 - 0.49 * np.exp(-(((t - 30.38) / 1.12) ** 2)))[:, None]
for dt, key in [(0, 79), (0.185, 84)]:
    tone(30.39 + dt, key, 0.105, 0.72, 0.04)
bus *= np.clip(t / 0.012, 0, 1)[:, None]
bus *= (0.5 - 0.5 * np.cos(np.pi * np.clip((DURATION - t) / 1.65, 0, 1)))[:, None]
bus = np.tanh(bus * 1.65)
bus *= 0.83 / np.max(abs(bus))
with wave.open(str(ROOT / "public" / "score.wav"), "wb") as wav:
    wav.setparams((2, 2, RATE, 0, "NONE", "NONE"))
    wav.writeframes(np.int16(bus * 32767).tobytes())
