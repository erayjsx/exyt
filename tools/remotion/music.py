import wave
from pathlib import Path

import numpy as np

D = Path(__file__).resolve().parent / "public"


def score():
    sr = 48000
    audio = np.zeros((80 * sr, 2))

    def play(start, note, duration, volume, decay, pan=0.5, attack=0.012):
        i = round(start * sr)
        segment = audio[i : i + int(duration * sr)]
        t = np.arange(len(segment)) / sr
        phase = t * 2 * np.pi * 440 * 2 ** ((note - 69) / 12)
        shape = (
            np.minimum(1, t / attack)
            * np.exp(-decay * t)
            * np.clip((duration - t) * 5, 0, 1)
        )
        signal = volume * shape * (np.sin(phase) + 0.14 * np.sin(2.004 * phase))
        segment += signal[:, None] * np.sqrt([1 - pan, pan])

    chords = [
        [38, 57, 61, 64, 66],
        [45, 56, 59, 61, 64],
        [40, 56, 59, 62, 66],
        [42, 57, 61, 64, 68],
    ]
    for bar in range(32):
        beat = 0.625
        start = bar * beat * 4
        chord = chords[(bar // 2) % 4]
        for k, n in enumerate(chord):
            play(start, n, 3.5, 0.13 if k == 0 else 0.046, 0.78, 0.3 + 0.1 * k, 0.14)
        for j, k in enumerate([2, 3, 4, 1, 3, 2, 4, 3]):
            if j in (3, 6) or (bar % 4 == 3 and j > 4):
                continue
            play(
                start + j * beat / 2,
                chord[k] + 12,
                1.6,
                0.048,
                3,
                0.28 if j % 2 else 0.72,
            )
        if 3 <= bar < 29:
            for j in (0, 2, 3.5):
                play(start + j * beat, 33, 0.32, 0.105, 13)
    for off, n in [(0, 83), (0.16, 88)]:
        play(59.9 + off, n, 1.5, 0.15, 3.6)
    audio[-sr * 3 :] *= np.linspace(1, 0, sr * 3)[:, None]
    with wave.open(str(D / "score.wav"), "wb") as wav:
        wav.setparams((2, 2, sr, 0, "NONE", "NONE"))
        wav.writeframes(np.int16(audio * (25000 / np.max(abs(audio)))).tobytes())


score()
