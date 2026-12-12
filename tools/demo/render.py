"""Generate the exyt walkthrough from unmodified Android recordings."""

import io
import math
import subprocess as sp
import sys
import wave
import xml.etree.ElementTree as ET
from functools import lru_cache
from pathlib import Path

import cv2 as cv
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"
D = Path(sys.argv[1]).expanduser().resolve()
W, H, FPS = 1920, 1080, 30
cv.setNumThreads(3)
path = ET.parse(RES / "values/exyt_mark.xml").find("string").text
svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="275 106 950 860"><path fill="white" d="{path}"/></svg>'
mark = Image.open(
    io.BytesIO(sp.check_output(["rsvg-convert", "-w", "400"], input=svg.encode()))
).convert("RGBA")
detail = cv.imread(str(ROOT / "docs/screenshots/03-token-detail.png"))


def smooth(x):
    x = min(1, max(0, x))
    return x * x * (3 - 2 * x)


def backdrop():
    y, x = np.mgrid[0:H, 0:W].astype("f")

    def light(cx, cy, w, h):
        return np.exp(-(((x - cx) / w) ** 2) - ((y - cy) / h) ** 2)[:, :, None]

    bg = np.array([25, 15, 13], dtype="f") + light(1430, 300, 510, 620) * [123, 47, 57]
    bg += light(1530, 915, 540, 360) * [100, 49, 15] + light(30, 30, 600, 470) * [
        26,
        9,
        9,
    ]
    bg += np.random.default_rng(72).normal(0, 1.4, (H, W, 1))
    bg *= 1 - 0.72 * light(1400, 1023, 316, 26)
    return np.uint8(bg)


base = backdrop()


def waves(frame, t):
    xs = np.arange(0, W + 9, 8)
    for i in range(34):
        ys = (
            1070
            + i * 4
            - 95 * np.cos(xs * 0.003 + t * 0.22 + i * 0.025)
            - 640 * (xs / 1920) ** 3
            + 90 * np.sin(xs * 0.005 + i * 0.054 + t * 0.26)
        )
        pts = np.array([xs, ys]).T.astype("i")
        cv.polylines(frame, [pts], False, (7 + i // 5, 4, 4), 1, cv.LINE_AA)


@lru_cache(None)
def font(size, weight):
    f = ImageFont.truetype(str(RES / "font/rubik.ttf"), size)
    f.set_variation_by_name(weight)
    return f


def txt(draw, x, y, s, size, color="#fafaff", weight="Medium", anchor="ls"):
    f = font(size, weight)
    box = draw.textbbox((x, y), s, font=f, anchor=anchor)
    assert box[0] >= 95 and box[2] <= (1000 if anchor == "ls" else 1825), (s, box)
    draw.text((x, y), s, font=f, fill=color, anchor=anchor)


def brand(pic, x, y, w):
    icon = mark.resize((w, round(w * 860 / 950)), Image.Resampling.LANCZOS)
    pic.paste(icon, (x, y), icon)
    txt(
        ImageDraw.Draw(pic),
        x + round(w * 1.22),
        y + round(0.83 * w),
        "exyt",
        w,
        "white",
        "Bold",
        "ls",
    )


# Start time, section, headline, explanatory copy
scenes = [
    (0, "SAMO    /    DEMO POSITION", "What could you|actually sell for?", ""),
    (
        8,
        "ANDROID WIDGET",
        "Your exit estimate,|at a glance.",
        "Refresh the widget to see quotes|for all five demo holdings.",
    ),
    (
        14,
        "ANDROID WIDGET",
        "One tap opens|the portfolio.",
        "See which token would cost|the most to sell.",
    ),
    (
        19,
        "MOBILE WALLET ADAPTER",
        "Connect a|Solana wallet.",
        "This Android recording uses|Solana Fake Wallet.",
    ),
    (
        27,
        "SIGN IN WITH SOLANA",
        "Prove ownership|with a message.",
        "Check the app domain and sign.|No funds move.",
    ),
    (
        36,
        "DEMO PORTFOLIO",
        "Start with the|spot price.",
        "CoinGecko prices the holdings.|Jupiter estimates sale proceeds.",
    ),
    (
        43,
        "JUPITER QUOTES",
        "How much|would you sell?",
        "Compare 10%, 25%, 50% and 100%|of the same SAMO balance.",
    ),
    (
        54,
        "EXIT COST HISTORY",
        "Watch the gap|over time.",
        "Track the difference between spot|value and estimated proceeds.",
    ),
    (
        59,
        "LIQUIDITY ALERTS",
        "Set your limit.",
        "Check pool liquidity, then choose|when exyt should alert you.",
    ),
    (
        66,
        "FIREBASE    /    TEST ALERT",
        "Test delivery|from Profile.",
        "The Worker sends a sample alert|through Firebase Cloud Messaging.",
    ),
    (
        73,
        "FIREBASE    /    TEST ALERT",
        "Open the alert.",
        "This test opens a simulated sale|for 25% of the SAMO balance.",
    ),
    (
        80,
        "SALE REVIEW    /    DEMO",
        "Check the quote|before selling.",
        "Compare the dollar estimate with|the expected USDC output.",
    ),
    (
        86,
        "SIMULATION",
        "Run a demo sale.",
        "Only the demo balance changes.|No transaction is broadcast.",
    ),
    (93, "", "Know your real exit.", "github.com/erayjsx/exyt"),
]


@lru_cache(None)
def captions(idx):
    start, tag, headline, body = scenes[idx]
    pic = Image.new("RGBA", (W, H))
    d = ImageDraw.Draw(pic)
    if start == 93:
        icon = mark.resize((130, 118), Image.Resampling.LANCZOS)
        pic.paste(icon, (735, 266), icon)
        txt(d, 892, 390, "exyt", 137, "white", "Bold", "lb")
        txt(d, 960, 550, headline, 86, "white", "SemiBold", "ms")
        txt(d, 960, 681, body, 40, "#bbc1ff", "Regular", "ms")
        txt(
            d,
            960,
            939,
            "Powered by CoinGecko API     /     On-chain data by GeckoTerminal     /     Quotes by Jupiter",
            28,
            "#c5c8df",
            "Regular",
            "ms",
        )
    else:
        brand(pic, 134, 95, 64)
        d.rounded_rectangle((136, 282, 183, 288), 3, fill="#9196ff")
        txt(d, 205, 295, tag, 27, "#b2b7ff", "Medium")
        for j, s in enumerate(headline.split("|")):
            txt(d, 130, 420 + 102 * j, s, 92, "#ffffff", "SemiBold")
        if start == 0:
            for x, num, label in [
                (134, "$7,713.22", "CoinGecko spot"),
                (560, "$6,831.09", "Est. sale value"),
            ]:
                txt(d, x, 655, label, 35, "#c3c6dc", "Regular")
                txt(d, x, 733, num, 64)
            d.line((515, 623, 515, 742), "#454960", 2)
            txt(d, 134, 826, "$882.13 below spot", 42, "#ff8079")
        else:
            for j, s in enumerate(body.split("|")):
                txt(d, 135, 657 + j * 60, s, 45, "#cdd1e5", "Regular")
        txt(
            d,
            135,
            964,
            "Powered by CoinGecko API   /   On-chain data by GeckoTerminal",
            26,
            "#a7acc7",
            "Regular",
        )
    rgba = cv.cvtColor(np.asarray(pic), cv.COLOR_RGBA2BGRA)
    alpha = rgba[:, :, 3:4].astype("f") / 255
    return np.uint8(base * (1 - alpha) + rgba[:, :, :3] * alpha), rgba[:, :, 3].copy()


def outline(w, h, r):
    angles = np.linspace(0, 2 * np.pi, 124, endpoint=False) + 0.00001
    c, s = np.cos(angles), np.sin(angles)
    return np.array(
        [(w / 2 - r) * np.sign(c) + r * c, (h / 2 - r) * np.sign(s) + r * s]
    ).T


def device(frame, screen, yaw, scale, cy):
    # Rounded metal chassis in world coordinates. The glass is at z=0.
    a = math.radians(yaw)

    def project(p, z=0):
        x, y = p.T
        k = scale * 2200 / (2200 + x * math.sin(a) - z * math.cos(a))
        return np.float32(
            np.stack((1395 + k * (x * math.cos(a) + z * math.sin(a)), cy + k * y), 1)
        )

    def fill(p, z, color):
        cv.fillConvexPoly(frame, np.int32(project(p, z) * 16), color, cv.LINE_AA, 4)

    shell = outline(434, 938, 63)
    for z in range(-45, -4, 2):
        v = int(49 + 26 * np.cos((z + 23) * 0.15) + 60 * np.exp(-(((z + 36) / 4) ** 2)))
        fill(shell, z, (v + 12, v + 6, v))
    for y, h in [(-199, 115), (-70, 70)]:
        btn = outline(7, h, 3) + [218, y]
        fill(btn, -20, (33, 29, 27))
        fill(btn, -16, (152, 145, 139))
        fill(btn, -13, (80, 73, 68))
    fill(shell, -4, (206, 196, 191))
    fill(outline(431, 935, 62), -3, (63, 55, 52))
    fill(outline(427, 931, 61), -2, (132, 125, 122))
    fill(outline(424, 928, 59), -1, (10, 8, 8))
    for x, y, r in [(-194, -448, 21), (191, 448, 21)]:
        glint = project(outline(r, 1, 0.45) + [x * 0.85, y * 1.04])
        cv.polylines(frame, [np.int32(glint)], True, (252, 241, 235), 1, cv.LINE_AA)
    h, w = screen.shape[:2]
    edge = project(outline(407, 904, 51))
    x, y, bw, bh = cv.boundingRect(edge)
    right, bottom = min(W, x + bw), min(H, y + bh)
    x, y = max(0, x), max(0, y)
    if x >= right or y >= bottom:
        return
    dst = project(
        np.float32([[-203.5, -452], [203.5, -452], [203.5, 452], [-203.5, 452]])
    ) - [x, y]
    M = cv.getPerspectiveTransform(
        np.float32([[0, 0], [w, 0], [w, h], [0, h]]), np.float32(dst)
    )
    plane = cv.warpPerspective(
        screen, M, (right - x, bottom - y), borderMode=cv.BORDER_REPLICATE
    )
    mask = np.zeros(plane.shape[:2], "uint8")
    cv.fillConvexPoly(mask, np.int32(edge - [x, y]), 255)
    if abs(yaw) > 1:
        sheen = np.zeros_like(plane)
        k = int((yaw + 32) / 32 * bw)
        cv.fillConvexPoly(
            sheen,
            np.int32([[k - 220, 0], [k - 100, 0], [k - 500, bh], [k - 620, bh]]),
            (13, 12, 10),
        )
        cv.addWeighted(plane, 1, sheen, min(1, abs(yaw) / 12), 0, plane)
    cv.copyTo(plane, mask, frame[y:bottom, x:right])
    center = tuple(np.int32(project(np.array([[0, -437]]))[0]))
    for radius, col in [(7, (46, 43, 40)), (6, (5, 4, 3)), (2, (32, 20, 14))]:
        cv.circle(frame, center, round(scale * radius), col, -1, cv.LINE_AA)


def compose(t, screen):
    idx = max(i for i, s in enumerate(scenes) if s[0] <= t)
    dt = t - scenes[idx][0]
    frame = np.zeros_like(base)
    waves(frame, t)
    cv.add(base, frame, frame)
    if t < 94:
        yaw = -32 * (1 - smooth(t / 2.6))
        scale = 1 - 0.14 * (1 - smooth(t / 2.6))
        cy = 540
        for begin, end, amount, shift in [
            (4.2, 8, 0.63, 290),
            (8, 14, 0.72, 230),
            (30, 35, 0.32, 140),
            (45, 53, 0.41, -40),
            (54, 59, 0.55, 104),
            (69, 78, 0.78, 348),
            (80, 85, 0.4, 135),
        ]:
            zoom = smooth((t - begin) / 0.85) * smooth((end - t) / 0.85)
            scale += amount * zoom
            cy += shift * zoom
        if t >= 92:
            out = smooth((t - 92) / 2)
            yaw = 28 * out
            scale *= 1 - 0.24 * out
            cy += 1080 * out
        device(frame, screen, yaw, scale, cy)
        # Touch coordinates from the two recorded 1080 x 2400 sessions.
        for hit, px, py in [
            (10.1, 895, 615),
            (14.78, 374, 748),
            (68.04, 406, 1240),
            (78.20, 373, 680),
            (84.07, 534, 2238),
            (87.84, 737, 2240),
        ]:
            progress = (t - hit + 0.18) / 0.4
            if 0 < progress < 1:
                pos = (
                    round(1395 + scale * (px / 1080 - 0.5) * 407),
                    round(cy + scale * (py / 2400 - 0.5) * 904),
                )
                ring = frame.copy()
                cv.circle(
                    ring, pos, round(8 + progress * 32), (255, 205, 180), 4, cv.LINE_AA
                )
                weight = math.sin(progress * math.pi) * 0.92
                cv.addWeighted(ring, weight, frame, 1 - weight, 0, frame)
    overlay, mask = captions(idx)
    f = smooth((dt - (0.75 if idx == 13 else 0)) / 0.44)
    if idx == 0:
        f = 0.65 + 0.35 * f
    if idx != 13:
        f *= smooth((scenes[idx + 1][0] - t) / 0.28)
    if f == 1:
        cv.copyTo(overlay, mask, frame)
    elif f > 0:
        cv.copyTo(cv.addWeighted(frame, 1 - f, overlay, f, 0), mask, frame)
    return frame


def prepare():
    for i in range(len(scenes)):
        captions(i)
    cv.imwrite(str(D / "poster.png"), compose(1.15, detail))


def score():
    sr = 48000
    audio = np.zeros((100 * sr, 2))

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
    for bar in range(40):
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
        if 3 <= bar < 37:
            for j in (0, 2, 3.5):
                play(start + j * beat, 33, 0.32, 0.105, 13)
    for off, n in [(0, 83), (0.16, 88)]:
        play(69.68 + off, n, 1.5, 0.15, 3.6)
    audio[-sr * 3 :] *= np.linspace(1, 0, sr * 3)[:, None]
    with wave.open(str(D / "score.wav"), "wb") as wav:
        wav.setparams((2, 2, sr, 0, "NONE", "NONE"))
        wav.writeframes(np.int16(audio * (25000 / np.max(abs(audio)))).tobytes())


def subtitles():
    def timestamp(n):
        return f"00:{n // 60:02d}:{n % 60:02d},000"

    with (D / "exyt.en.vtt").open("w") as out:
        out.write("WEBVTT\n\n")
        for i, (t, _, title, body) in enumerate(scenes):
            end = scenes[i + 1][0] if i + 1 < len(scenes) else 100
            interval = timestamp(t) + " --> " + timestamp(end)
            if not t:
                body = "SAMO at spot $7,713.22 · Estimated sale $6,831.09"
            out.write(
                interval.replace(",", ".")
                + "\n"
                + (title + "\n" + body).replace("|", " ")
                + "\n\n"
            )


# Timeline in output seconds. FFmpeg normalizes variable frame rate recordings.
cuts = [
    (0, 8, "detail", 0, 0),
    (8, 19, "widget", 0, 10),
    (19, 22, "tour", 2, 5.9),
    (22, 27, "tour", 11.8, 21.8),
    (27, 30, "tour", 28.8, 32.8),
    (30, 36, "tour", 39, 47.8),
    (36, 43, "tour", 50.6, 58.5),
    (43, 54, "tour", 58.5, 63.9),
    (54, 59, "detail", 0, 0),
    (59, 66, "tour", 64, 71.5),
    (66, 90, "delivery", 0, 24),
    (90, 100, "end", 0, 0),
]


def screens(seconds):
    for a, b, name, start, end in cuts:
        if a >= seconds:
            break
        count = (min(b, seconds) - a) * FPS
        if name in ("detail", "end"):
            still = detail if name == "detail" else cv.imread(str(D / "end.png"))
            for _ in range(count):
                yield still
            continue
        rate = FPS * (b - a) / (end - start)
        cmd = [
            "ffmpeg",
            "-loglevel",
            "error",
            "-ss",
            str(start),
            "-i",
            str(D / (name + ".mp4")),
            "-vf",
            f"fps={rate},scale=720:1600:flags=lanczos,tpad=stop_mode=clone:stop_duration=1",
            "-frames:v",
            str(count),
            "-pix_fmt",
            "bgr24",
            "-f",
            "rawvideo",
            "-",
        ]
        with sp.Popen(cmd, stdout=sp.PIPE) as proc:
            for _ in range(count):
                buf = proc.stdout.read(720 * 1600 * 3)
                yield np.frombuffer(buf, np.uint8).reshape(1600, 720, 3)
            if proc.wait():
                raise RuntimeError(name)


def render(seconds):
    name = "exyt-demo.mp4" if seconds == 100 else "intro.mp4"
    cmd = [
        "ffmpeg",
        "-loglevel",
        "error",
        "-y",
        "-f",
        "rawvideo",
        "-pix_fmt",
        "bgr24",
        "-s",
        "1920x1080",
        "-r",
        "30",
        "-i",
        "-",
        "-i",
        str(D / "score.wav"),
        "-c:v",
        "libx264",
        "-preset",
        "veryfast",
        "-crf",
        "17",
        "-pix_fmt",
        "yuv420p",
        "-c:a",
        "aac",
        "-b:a",
        "160k",
        "-movflags",
        "+faststart",
        "-t",
        str(seconds),
        str(D / name),
    ]
    with sp.Popen(cmd, stdin=sp.PIPE) as enc:
        for n, screen in enumerate(screens(seconds)):
            frame = compose(n / FPS, screen)
            enc.stdin.write(frame)
            if n % 150 == 0:
                print(n // FPS, flush=True)
        enc.stdin.close()
        if enc.wait():
            raise RuntimeError(name)


if __name__ == "__main__":
    prepare()
    score()
    subtitles()
    render(8 if "--intro" in sys.argv else 100)
