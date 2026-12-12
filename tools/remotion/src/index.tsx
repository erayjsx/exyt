import React from "react";
import {
  AbsoluteFill,
  Audio,
  Composition,
  Img,
  Freeze,
  OffthreadVideo,
  registerRoot,
  interpolate,
  interpolateColors,
  staticFile,
  useCurrentFrame,
  delayRender,
  continueRender,
  cancelRender,
} from "remotion";

const font = new FontFace("Rubik", "url(" + staticFile("rubik.ttf") + ")", {
  weight: "300 900",
});
const handle = delayRender("Rubik");
font
  .load()
  .then((f) => {
    document.fonts.add(f);
    continueRender(handle);
  })
  .catch(cancelRender);
const paper = "#f5f3ed",
  ink = "#171715",
  rust = "#b53b1c";
const ease = (x: number) => {
  const v = Math.min(1, Math.max(0, x));
  return v * v * (3 - 2 * v);
};
const Mark = ({ dark = false }: { dark?: boolean }) => (
  <div
    style={{
      display: "flex",
      alignItems: "center",
      gap: 16,
      fontWeight: 650,
      letterSpacing: -3,
      fontSize: 67,
    }}
  >
    <Img
      src={staticFile("exyt.svg")}
      style={{ width: 63, filter: dark ? "invert(1)" : "none" }}
    />
    exyt
  </div>
);

function Phone({
  x,
  y = 540,
  size = 1,
  tilt = 0,
  turn = 0,
  children,
}: {
  x: number;
  y?: number;
  size?: number;
  tilt?: number;
  turn?: number;
  children: React.ReactNode;
}) {
  return (
    <div
      style={{
        position: "absolute",
        left: x - 231,
        top: y - 497,
        width: 462,
        height: 994,
        transform:
          "perspective(2400px) scale(" +
          size +
          ") rotateZ(" +
          tilt +
          "deg) rotateY(" +
          turn +
          "deg)",
        transformStyle: "preserve-3d",
      }}
    >
      <AbsoluteFill
        style={{
          borderRadius: 52,
          background: "#151515",
          transform: "translateZ(-39px)",
          boxShadow: "18px 42px 58px #1c1a152b, 2px 10px 24px #1c1a1533",
        }}
      />
      {[218, 373].map((top, i) => (
        <div
          key={i}
          style={{
            position: "absolute",
            right: -4,
            top,
            width: 9,
            height: i ? 81 : 127,
            borderRadius: 4,
            background:
              "linear-gradient(#222,#aaa 4%,#555 5%,#292929 98%,#777)",
            transform: "translateZ(-8px)",
          }}
        />
      ))}
      {[...Array(turn === 0 ? 1 : 10)].map((_, i) => (
        <AbsoluteFill
          key={i}
          style={{
            transform: "translateZ(" + (turn === 0 ? 0 : -36 + 4 * i) + "px)",
            borderRadius: 51,
            background:
              "linear-gradient(128deg,#454543,#efeeea 8%,#282826 24%,#8a8986 56%,#313131 78%,#f0efed 94%,#222)",
            filter:
              "brightness(" +
              (turn === 0 || i === 9 ? 1 : 0.47 + i * 0.035) +
              ")",
          }}
        />
      ))}
      <AbsoluteFill
        style={{
          inset: 4,
          width: "auto",
          height: "auto",
          borderRadius: 47,
          background: "#070707",
          boxShadow: "inset 0 0 0 2px #222",
          transform: "translateZ(1px)",
        }}
      >
        <div
          style={{
            position: "absolute",
            inset: 11,
            borderRadius: 36,
            overflow: "hidden",
            background: "#15161b",
          }}
        >
          {children}
          <div
            style={{
              position: "absolute",
              top: 8,
              left: 208,
              width: 16,
              height: 16,
              borderRadius: 20,
              background:
                "radial-gradient(#141820 15%, #020203 45%, #1a191a 78%)",
            }}
          />
        </div>
      </AbsoluteFill>
    </div>
  );
}

const full = { width: "100%", height: "100%", objectFit: "cover" } as const;
const Opening = ({ t }: { t: number }) => {
  return (
    <>
      <div style={{ position: "absolute", left: 116, top: 263, width: 814 }}>
        <div style={{ fontSize: 41, fontWeight: 450 }}>
          Selling all your SAMO · Demo
        </div>
        <div style={{ marginTop: 55, borderTop: "2px solid #b6b4ad" }}>
          {[
            ["Spot value", "$7,713.22"],
            ["Sale estimate", "$6,835.56"],
          ].map(([label, value]) => (
            <div
              key={label}
              style={{
                display: "flex",
                alignItems: "center",
                justifyContent: "space-between",
                height: 115,
                borderBottom: "2px solid #b6b4ad",
                fontSize: 37,
              }}
            >
              {label}
              <span
                style={{ fontSize: 68, fontWeight: 470, letterSpacing: -2 }}
              >
                {value}
              </span>
            </div>
          ))}
        </div>
        <div
          style={{
            color: rust,
            fontSize: 146,
            lineHeight: 1.1,
            fontWeight: 540,
            letterSpacing: -8,
            marginTop: 35,
            transform: "translateY(" + (1 - ease(t / 0.65)) * 24 + "px)",
          }}
        >
          −$877.66
        </div>
        <div style={{ fontSize: 40, marginTop: 10 }}>11.4% below spot</div>
      </div>
    </>
  );
};
// Timeline in seconds. Source recordings play at their native rate and hold
// the last valid frame long enough for the next screen to settle.
const clips = [
  [0, 6, "detail.png", 0],
  [6, 14, "widget", 9],
  [14, 18, "phone-start.png", 0],
  [18, 22, "phone-before.png", 0],
  [22, 25, "phone-success.png", 0],
  [25, 27, "phone-profile.png", 0],
  [27, 30, "phone-chooser.png", 0],
  [30, 40, "market", 10],
  [40, 44, "ladder.png", 0],
  [44, 48, "pool.png", 0],
  [48, 69, "alert", 21],
  [69, 72, "end.png", 0],
] as const;
const parts = [
  [6, "Home screen", "Your exit value.", "Five holdings in one widget."],
  [11, "Portfolio", "Tap for details.", ""],
  [14, "Android", "Connect with\nSolflare.", ""],
  [
    18,
    "Sign In With Solana",
    "Check the domain.",
    "exyt-api.erayjs.workers.dev",
  ],
  [22, "Sign In With Solana", "Wallet verified.", "No funds moved."],
  [27, "Wallets", "Demo mode.", "Simulated balances."],
  [30, "Demo portfolio", "Why SAMO first?", "Highest cost to sell."],
  [35, "Price history", "Track the gap.", "Spot value vs. sale estimate."],
  [40, "SAMO · Demo", "Cost by sale size", ""],
  [44, "Exit plan", "Alert me at 10%.", "Full-sale cost"],
  [
    48,
    "Test notification",
    "Send a test alert.",
    "Check delivery on your phone.",
  ],
  [56, "Test notification", "Tap to review.", "Sell 25% of SAMO?"],
  [62, "Demo sale", "Check the quote.", "USD estimate and USDC output."],
  [67, "Simulation", "Demo balance\nupdated.", "No transaction sent."],
] as const;
const fps = 30;
const ramp = (t: number, a: number, b: number) => ease((t - a) / (b - a));

// Use the real frames on both sides of a blank Android activity switch.
// Dissolve only the glass, leaving the camera and metal frame in motion.
function Screen({ name, length }: { name: string; length: number }) {
  const frame = useCurrentFrame();
  if (!length) return <Img src={staticFile(name)} style={full} />;
  const media = (
    <OffthreadVideo muted src={staticFile(name + ".mp4")} style={full} />
  );
  // Smooth the launcher, wallet and notification-shade switches too.
  const gaps: Record<string, number[][]> = {
    widget: [[147, 190, 155]],
    alert: [
      [255, 273, 263],
      [378, 441, 414],
    ],
  };
  const gap = gaps[name]?.find(
    ([before, after]) => frame > before && frame < after,
  );
  if (gap) {
    const mix = ramp(frame, gap[2] - 8, gap[2] + 10);
    return (
      <>
        {mix < 1 && (
          <AbsoluteFill>
            <Freeze frame={gap[0]}>{media}</Freeze>
          </AbsoluteFill>
        )}
        {mix > 0 && (
          <AbsoluteFill style={{ opacity: mix }}>
            <Freeze frame={gap[1]}>{media}</Freeze>
          </AbsoluteFill>
        )}
      </>
    );
  }
  return frame >= length * fps - 1 ? (
    <Freeze frame={length * fps - 2}>{media}</Freeze>
  ) : (
    media
  );
}

// Each key is [time, x, y, scale, roll, yaw]. Paired holds protect reading time.
const path = [
  [0, 1430, 685, 1.23, 6, -19],
  [1.6, 1430, 605, 1.06, 0, 0],
  [5.6, 1430, 605, 1.06, 0, 0],
  [6.7, 1413, 954, 1.825, 0, 0],
  [10.45, 1413, 954, 1.825, 0, 0],
  [11.55, 1413, 540, 0.945, 0, 0],
  [13.35, 1413, 540, 0.945, 0, 0],
  [14.65, 535, 540, 0.945, 0, 0],
  [15.6, 535, 540, 0.945, 0, 0],
  [16.65, 535, 305, 1.48, 0, 0],
  [17.55, 535, 305, 1.48, 0, 0],
  [18.7, 535, 980, 1.86, 0, 0],
  [26.45, 535, 980, 1.86, 0, 0],
  [27.7, 535, 146, 1.68, 0, 0],
  [29.35, 535, 146, 1.68, 0, 0],
  [30.65, 1413, 540, 0.945, 0, 0],
  [34, 1413, 540, 0.945, 0, 0],
  [35.3, 1413, 750, 1.4, 0, 0],
  [38.9, 1413, 750, 1.4, 0, 0],
  [40.3, 1413, 449, 1.91, 0, 0],
  [43.4, 1413, 449, 1.91, 0, 0],
  [44.6, 1413, 124, 1.66, 0, 0],
  [47.35, 1413, 124, 1.66, 0, 0],
  [48.65, 535, 540, 0.945, 0, 0],
  [51.2, 535, 540, 0.945, 0, 0],
  [52.4, 535, 954, 1.825, 0, 0],
  [60.8, 535, 954, 1.825, 0, 0],
  [62.2, 535, 645, 1.425, 0, 0],
  [65, 535, 645, 1.425, 0, 0],
  [66.1, 535, 540, 0.945, 0, 0],
  [71.3, 535, 540, 0.945, 0, 0],
  [72.55, 270, 735, 0.69, -6, 19],
];
function Camera({ t }: { t: number }) {
  const [x, y, size, tilt, turn] = [1, 2, 3, 4, 5].map((i) =>
    interpolate(
      t,
      path.map((k) => k[0]),
      path.map((k) => k[i]),
      { easing: ease, extrapolateRight: "clamp" },
    ),
  );
  const arc = (a: number, b: number) =>
    t <= a || t >= b ? 0 : Math.sin(Math.PI * ramp(t, a, b)) ** 2;
  const swing = arc(13.35, 14.65) - arc(29.35, 30.65) + arc(47.35, 48.65);
  return (
    <AbsoluteFill style={{ opacity: 1 - ramp(t, 71.35, 72.5) }}>
      <Phone
        x={x}
        y={y - 24 * Math.abs(swing)}
        size={size - 0.09 * Math.abs(swing)}
        tilt={tilt - 3 * swing}
        turn={turn + 15 * swing}
      >
        {clips
          .filter(([a, b]) => t >= a && t < b + 0.5)
          .map(([a, , name, length]) => (
            <AbsoluteFill
              key={name}
              style={{
                opacity: a === 0 ? 1 : ramp(t, a, a + 0.31),
              }}
            >
              <Freeze frame={Math.round((t - a) * fps)}>
                <Screen name={name} length={length} />
              </Freeze>
            </AbsoluteFill>
          ))}
      </Phone>
    </AbsoluteFill>
  );
}
function Stage({ t }: { t: number }) {
  const [start, section, title, note] = parts.filter((p) => p[0] <= t).at(-1)!;
  const next = parts.find((p) => p[0] > t)?.[0] ?? 72;
  const ladder = start === 40;
  const age = t - start;
  const show = ramp(age, 0, 0.43) * (1 - ramp(t, next - 0.38, next));
  return (
    <div
      style={{
        position: "absolute",
        top: ladder ? 234 : 307,
        width: 788,
        opacity: show,
        transform:
          "translateY(" +
          (32 * (1 - ramp(age, 0, 0.49)) - 20 * ramp(t, next - 0.38, next)) +
          "px)",
      }}
    >
      <div
        style={{
          fontSize: 33,
          color: "inherit",
          opacity: 0.78,
          marginBottom: 37,
        }}
      >
        {section}
      </div>
      {ladder ? (
        <>
          <div
            style={{
              fontWeight: 530,
              fontSize: 78,
              letterSpacing: -4,
              marginBottom: 40,
            }}
          >
            Cost by sale size
          </div>
          {["10", "25", "50", "100"].map((n, i) => (
            <div
              key={n}
              style={{
                display: "flex",
                alignItems: "center",
                gap: 32,
                height: 96,
                fontSize: 42,
                opacity: ease((age - i * 0.21) / 0.72),
              }}
            >
              <span style={{ width: 120 }}>{n}%</span>
              <div style={{ width: 405 }}>
                <div
                  style={{
                    height: 15,
                    background: i === 3 ? "#ff946d" : paper,
                    width:
                      ([1.5, 3.3, 6.1, 11.4][i] / 11.4) *
                      405 *
                      ease((age - i * 0.21) / 0.68),
                  }}
                />
              </div>
              <span>{[1.5, 3.3, 6.1, 11.4][i]}%</span>
            </div>
          ))}
        </>
      ) : (
        <>
          <div
            style={{
              fontWeight: 510,
              fontSize: 91,
              letterSpacing: -4.4,
              lineHeight: 1.04,
              whiteSpace: "pre",
            }}
          >
            {title}
          </div>
          <div
            style={{
              fontSize: 38,
              whiteSpace: "pre",
              lineHeight: 1.36,
              marginTop: 48,
              color: "inherit",
              opacity: 0.78,
            }}
          >
            {note}
          </div>
        </>
      )}
    </div>
  );
}

function Film() {
  // Map original capture seconds to 12-frame steps, keeping the footage and camera in sync.
  const sourceFrame = Math.round(
    interpolate(
      useCurrentFrame(),
      [0, 9, 16, 20, 25, 30, 36, 40, 47, 54, 61, 66, 75, 82, 88, 94, 100].map(
        (step) => step * 12,
      ),
      [0, 6, 11, 14, 18, 22, 27, 30, 35, 40, 44, 48, 56, 62, 67, 72, 76],
    ) * fps,
  );
  const t = sourceFrame / fps;
  const side = (t >= 14 && t < 30) || t >= 48;
  const light =
    ramp(t, 13.5, 14.5) -
    ramp(t, 29.5, 30.5) +
    ramp(t, 39.5, 40.5) -
    ramp(t, 47.5, 48.5);
  const bg = interpolateColors(light, [0, 1], [paper, "#202124"]);
  const switchTimes = [14, 30, 40, 48];
  const textFade = switchTimes.reduce(
    (a, n) =>
      a * (1 - ramp(t, n - 0.67, n - 0.24) + ramp(t, n + 0.22, n + 0.67)),
    1,
  );
  const finish = ramp(t, 72, 72.75);
  return (
    <AbsoluteFill
      style={{
        fontFamily: "Rubik",
        background: bg,
        color: light > 0.5 ? paper : ink,
        letterSpacing: "-.025em",
        overflow: "hidden",
      }}
    >
      <Audio src={staticFile("score.wav")} volume={0.68} />
      {t < 73 && <Camera t={t} />}
      {t < 72 && (
        <AbsoluteFill style={{ opacity: textFade * (1 - ramp(t, 71.35, 72)) }}>
          <div
            style={{ position: "absolute", left: side ? 1065 : 110, top: 86 }}
          >
            <Mark dark={light > 0.5} />
          </div>
          {t < 6 ? (
            <AbsoluteFill
              style={{
                opacity: 1 - ramp(t, 5.58, 6),
                transform: "translateY(" + -22 * ramp(t, 5.5, 6) + "px)",
              }}
            >
              <Opening t={t} />
            </AbsoluteFill>
          ) : (
            <div style={{ position: "absolute", left: side ? 1065 : 110 }}>
              <Stage t={t} />
            </div>
          )}
          <div
            style={{
              position: "absolute",
              bottom: 62,
              left: side ? 1065 : 110,
              fontSize: 27,
              opacity: 0.75,
            }}
          >
            Powered by CoinGecko API and Seeker
          </div>
        </AbsoluteFill>
      )}
      {t >= 72 && (
        <AbsoluteFill
          style={{
            alignItems: "center",
            justifyContent: "center",
            opacity: finish,
            transform: "translateY(" + (1 - finish) * 44 + "px)",
          }}
        >
          <div style={{ transform: "scale(1.65)", marginBottom: 85 }}>
            <Mark />
          </div>
          <div style={{ fontSize: 116, letterSpacing: -6, fontWeight: 530 }}>
            Know your real exit.
          </div>
          <div
            style={{
              fontSize: 43,
              marginTop: 52,
              opacity: ramp(t, 72.4, 73.15),
            }}
          >
            github.com/erayjsx/exyt
          </div>
          <div style={{ position: "absolute", bottom: 76, fontSize: 30 }}>
            Powered by CoinGecko API and Seeker
          </div>
        </AbsoluteFill>
      )}
    </AbsoluteFill>
  );
}
registerRoot(() => (
  <Composition
    id="Exyt"
    component={Film}
    fps={fps}
    width={1920}
    height={1080}
    durationInFrames={40 * fps}
  />
));
