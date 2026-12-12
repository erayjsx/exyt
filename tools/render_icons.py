"""Build every fallback icon from the Android vector using librsvg and ImageMagick."""
from pathlib import Path
from subprocess import run
from xml.etree import ElementTree

root = Path(__file__).resolve().parents[1]
res = root / "app/src/main/res"
web = root / "server/public"
path = ElementTree.parse(res / "values/exyt_mark.xml").find("string").text


def render(size, radius, target):
    svg = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1000 1000">
      <rect width="1000" height="1000" rx="{radius}" fill="#15161b"/>
      <path transform="translate(500 500) scale(.59) translate(-750 -536)" fill="white" d="{path}"/>
    </svg>"""
    png = run(["rsvg-convert", "-w", str(size), "-h", str(size)],
              input=svg.encode(), capture_output=True, check=True).stdout
    if target.suffix == ".png":
        target.write_bytes(png)
    else:
        run(["magick", "png:-", "-define", "webp:lossless=true", target], input=png, check=True)


for density, size in zip(["mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"], [48, 72, 96, 144, 192]):
    folder = res / f"mipmap-{density}"
    render(size, 220, folder / "ic_launcher.webp")
    render(size, 500, folder / "ic_launcher_round.webp")
render(192, 220, web / "icon.png")
render(512, 220, web / "exyt.png")
run(["magick", web / "exyt.png", "-define", "icon:auto-resize=64,48,32,16", web / "favicon.ico"], check=True)
