# exyt walkthrough

Remotion composition **Exyt** runs for 80 seconds at 1920 × 1080 and 30 fps. The launcher, app, test notification and wallet are Android recordings. The device frame, camera moves, type, comparison chart and closing mark are rendered in React. The chart uses the four costs from the ladder screenshot. The soundtrack is generated locally.

## Edit an existing cut

Use Node 22 and FFmpeg. From this folder, run `npm ci` and `npm run studio` once the media below is in place. The composition lives in `src/index.tsx`. Edit the scene timings, text and shot framing there. Preview a still or a range before rendering the full film.

```sh
npm run check
npx remotion still src/index.tsx Exyt out/poster.png --frame=30
npx remotion render src/index.tsx Exyt out/widget.mp4 --frames=210-479
npm run render -- --concurrency=4 --crf=16 --jpeg-quality=94
ffmpeg -y -i out/demo.mp4 -c copy -movflags +faststart out/web.mp4
```

## Prepare captures

Keep raw captures and the generated public directory local. The repository includes the source and final MP4. Rebuilding on a different machine requires the recordings or new captures. Use an isolated Android launcher with demo balances and no personal notifications. Never record credentials.

| Input | Content |
| --- | --- |
| tour.mp4 | 720×1600 Solana Fake Wallet connection and message signing from the earlier walkthrough |
| widget.mp4 | Refresh and open the app from the Android home screen |
| market.mp4 | Open SAMO from Holdings, then scroll from its history to the exit ladder |
| detail.png, ladder.png, pool.png | Three frames from that market session |
| delivery.mp4, end.png | Request a real test push, open it, run the simulation and capture the result |

The last four rows use 1080×2400. After changing the footage, update trim points in prepare.py and check that numbers, source credits, captions and sound cues still match. Use Python 3 with NumPy.

```sh
python3 prepare.py "$HOME/Movies/exyt-121"
python3 music.py
```

The release and the Worker use the same web MP4. The caption file lives in server/public/exyt.en.vtt. Before publishing, check the whole timeline for clipped text, private data, stale prices and misleading transitions between demo sessions.
