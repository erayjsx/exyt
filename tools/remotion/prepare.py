"""Cut only the selected Android frames. Retain the source captures locally."""

import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

here = Path(__file__).resolve().parent
src = Path(sys.argv[1]).expanduser().resolve()
dest = here / "public"
dest.mkdir(exist_ok=True)
res = here.parents[1] / "app/src/main/res"
shutil.copy(res / "font/rubik.ttf", dest)
path = ET.parse(res / "values/exyt_mark.xml").find("string").text
(dest / "exyt.svg").write_text(
    f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="275 106 950 860"><path d="{path}"/></svg>'
)
for image in ["detail", "end", "pool", "ladder"]:
    shutil.copy(src / (image + ".png"), dest)
# Only masked captures of the app are used. Never stage a raw wallet screen.
for name in ["start", "before", "success", "profile", "chooser"]:
    shutil.copy(src / "revision/live" / f"phone-{name}.png", dest)
# (filename, recording, first second, last second, output seconds)
cuts = [
    ("widget", "widget", 0, 9.3, 9),
    ("market", "market", 0, 10.5, 10),
    ("alert", "delivery", 0, 26.9, 21),
]
for name, video, start, end, duration in cuts:
    if len(sys.argv) > 2 and name not in sys.argv[2:]:
        continue
    subprocess.run(
        [
            "ffmpeg",
            "-loglevel",
            "error",
            "-y",
            "-ss",
            str(start),
            "-i",
            str(src / (video + ".mp4")),
            "-vf",
            f"setpts=(PTS-STARTPTS)*{duration / (end - start)},fps=30,scale=810:1800:flags=lanczos,tpad=stop_mode=clone:stop_duration=4",
            "-frames:v",
            str(duration * 30),
            "-c:v",
            "libx264",
            "-threads",
            "4",
            "-preset",
            "veryfast",
            "-crf",
            "14",
            "-g",
            "30",
            "-an",
            "-pix_fmt",
            "yuv420p",
            str(dest / (name + ".mp4")),
        ],
        check=True,
    )
