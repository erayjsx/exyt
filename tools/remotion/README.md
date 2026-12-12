# exyt walkthrough

Remotion composition **Exyt** runs for 40 seconds at 1920 × 1080 and 30 fps. The launcher, app and test push use Android recordings. The wallet chapter uses masked exyt screenshots from a physical phone before and after sign-in. The device frame, camera moves, type, comparison chart and closing mark are rendered in React. The chart uses the four costs from the ladder screenshot. The 120 BPM soundtrack is generated locally. The phone follows a continuous camera path. The screen dissolves between clips independently of the camera.

## Edit an existing cut

Use Node 22 and FFmpeg. From this folder, run `npm ci` and `npm run studio` once the media below is in place. The composition lives in `src/index.tsx`. Edit the visual timing in Film (12 frames per step, independent of the music), scene timings, text and shot framing there. Preview a still or a range before rendering the full film.

```sh
npm run check
npx remotion still src/index.tsx Exyt out/poster.png --frame=30
npx remotion render src/index.tsx Exyt out/widget.mp4 --frames=108-239
npm run render -- --concurrency=4 --crf=16 --jpeg-quality=94
ffmpeg -y -i out/demo.mp4 -c copy -movflags +faststart out/web.mp4
```

## Prepare captures

Keep raw captures and the generated public directory local. The repository includes the source and final MP4. Rebuilding on a different machine requires the recordings or new captures. Use an isolated Android launcher with demo balances and no personal notifications. Never record credentials.

| Input | Content |
| --- | --- |
| revision/live/phone-*.png | Five redacted app captures from the Android phone, using the names in prepare.py |
| widget.mp4 | Refresh and open the app from the Android home screen |
| market.mp4 | Open SAMO from Holdings, then scroll from its history to the exit ladder |
| detail.png, ladder.png, pool.png | Three frames from that market session |
| delivery.mp4, end.png | Request a real test push, open it, run the simulation and capture the result |

The last four rows use 1080×2400. After changing the footage, update trim points in prepare.py and check that numbers, source credits, captions and sound cues still match. Use Python 3 with NumPy.

```sh
python3 prepare.py "$HOME/Movies/exyt-121"
python3 music.py
```

This is a local preview. The 76-second cut uses exyt.en.vtt in this folder. The deployed 80-second cut has its own captions in server/public. Before publishing, check the whole timeline for clipped text, private data, stale prices and misleading transitions between demo sessions.
