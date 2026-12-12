# exyt Android walkthrough

The 100-second film combines screen captures from the running app with a projected phone frame, the Android vector mark, Rubik and an original synthesized score. Prices are snapshots from separate sessions. Only the opening comparison uses the two figures from the same still in `docs/screenshots/03-token-detail.png`. The notification is a live Firebase test with a fixed payload. All sales are simulated.

## Rebuild

Use Python 3.12, FFmpeg with libx264, ImageMagick and rsvg-convert. Keep raw captures outside the repo. The edit points in `render.py` match these local sources at their original timestamps.

| Input | Content |
| --- | --- |
| tour.mp4 | 720×1600 onboarding, Solana Fake Wallet, SIWS, holdings, quotes, plan |
| widget.mp4 | 1080×2400 Android launcher, refresh and open |
| delivery.mp4 | 1080×2400 Profile to Firebase notification to simulation |
| end.png | 1080×2400 completed simulation from the same session |

Run from the repository root. Set D to the capture directory. For new captures, update the cuts, taps, prices and captions before rendering.

```sh
D="$HOME/Movies/exyt-final"
uv venv --python 3.12 "$D/.venv"
uv pip install --python "$D/.venv/bin/python" numpy==2.5.5 opencv-python-headless==5.1.0.95 pillow==13.0.0
"$D/.venv/bin/python" tools/demo/render.py "$D" --intro
"$D/.venv/bin/python" tools/demo/render.py "$D"
ffmpeg -y -i "$D/exyt-demo.mp4" -c:v libx264 -crf 20 -preset medium -c:a copy -movflags +faststart "$D/web.mp4"
magick "$D/poster.png" -quality 90 "$D/exyt-poster.webp"
```

Review the complete edit for private notifications and wallet information. Check audio, text and tap timing before copying web.mp4 to server/public/exyt-demo.mp4 alongside exyt.en.vtt and exyt-poster.webp. Keep the first export for video platforms.
