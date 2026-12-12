import React from "react";
import {
  AbsoluteFill,
  Audio,
  Sequence,
  Composition,
  Img,
  Freeze,
  OffthreadVideo,
  registerRoot,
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
      {[...Array(10)].map((_, i) => (
        <AbsoluteFill
          key={i}
          style={{
            transform: "translateZ(" + (-36 + 4 * i) + "px)",
            borderRadius: 51,
            background:
              "linear-gradient(128deg,#454543,#efeeea 8%,#282826 24%,#8a8986 56%,#313131 78%,#f0efed 94%,#222)",
            filter: "brightness(" + (i === 9 ? 1 : 0.47 + i * 0.035) + ")",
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
  const enter = ease(t / 2.2);
  return (
    <>
      <div style={{ position: "absolute", top: 77, left: 116 }}>
        <Mark />
      </div>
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
      <Phone
        x={1430}
        y={685 - 80 * enter}
        size={1.23 - 0.17 * enter}
        tilt={6 - 6 * enter}
        turn={-19 + 19 * enter}
      >
        <Img style={full} src={staticFile("detail.png")} />
      </Phone>
      <div
        style={{
          position: "absolute",
          bottom: 63,
          left: 116,
          fontSize: 27,
          color: "#555550",
        }}
      >
        Powered by CoinGecko API and Seeker
      </div>
    </>
  );
};
const clips = [
  [7, 16, "widget"],
  [16, 19, "connect"],
  [19, 23, "auth"],
  [23, 25, "verify"],
  [25, 28, "message"],
  [28, 31, "verified"],
  [31, 41, "market"],
  [41, 46, "ladder.png"],
  [46, 51, "pool.png"],
  [51, 72, "alert"],
  [72, 75, "end.png"],
] as const;
const parts = [
  [
    7,
    "Home screen",
    "What would I\nget today?",
    "Refresh the widget to check the estimate\nacross five demo holdings.",
  ],
  [
    12,
    "Portfolio",
    "Open the\nbreakdown.",
    "Tap the widget to see which token\ncosts the most to sell.",
  ],
  [
    16,
    "Android emulator",
    "Connect a\nwallet.",
    "This recording uses Solana Fake Wallet.",
  ],
  [
    23,
    "Sign In With Solana",
    "Verify your\nwallet.",
    "Sign a message for exyt.\nNo funds move.",
  ],
  [
    31,
    "Demo portfolio",
    "Why is SAMO\nfirst?",
    "Holdings are sorted by the cost\nof selling the full balance.",
  ],
  [
    36,
    "Price history",
    "Track the gap.",
    "Each point compares the spot value\nwith an estimated sale at that time.",
  ],
  [41, "SAMO · Demo", "Cost by sale size", ""],
  [
    46,
    "Exit plan",
    "When should\nI be alerted?",
    "This plan watches for the cost of a full\nsale to cross 10%.",
  ],
  [
    51,
    "Test notification",
    "Try the alert.",
    "A sample push goes to this phone.\nNo price change is required.",
  ],
  [
    59,
    "Test notification",
    "Tap to review.",
    "The notification opens a quote for\n25% of the demo SAMO balance.",
  ],
  [
    65,
    "Demo sale",
    "Check the\namount.",
    "The dollar estimate and the expected\nUSDC output are shown separately.",
  ],
  [
    70,
    "Simulation",
    "Only the demo\nbalance changes.",
    "No transaction is sent.",
  ],
] as const;
// Hold the actual frames either side of Android's blank activity transitions.
function Recording({ name }: { name: string }) {
  const frame = useCurrentFrame();
  const media = (
    <OffthreadVideo muted src={staticFile(name + ".mp4")} style={full} />
  );
  if (name === "widget" && frame >= 148 && frame < 190) {
    return <Freeze frame={frame < 154 ? 147 : 190}>{media}</Freeze>;
  }
  if (name === "alert" && frame >= 379 && frame < 441) {
    return <Freeze frame={frame < 414 ? 378 : 441}>{media}</Freeze>;
  }
  return media;
}

function Stage({ t }: { t: number }) {
  const [start, section, title, note] = parts.filter((p) => p[0] <= t).at(-1)!;
  const wallet = t >= 16 && t < 31;
  const left = wallet || (t >= 51 && t < 75);
  const dark = wallet || (t >= 41 && t < 51);
  const close = t >= 19 && t < 31;
  const zoom = (a: number, b: number) =>
    ease((t - a) / 0.7) * ease((b - t) / 0.7);
  const top = zoom(7, 12.1) + zoom(34.8, 39.5) * 0.52 + zoom(54.1, 64);
  const review = zoom(65, 69);
  const ladder = t >= 41 && t < 46,
    plan = t >= 46 && t < 51;
  const size = close
    ? 1.86
    : ladder
      ? 1.91
      : plan
        ? 1.66
        : 0.945 + top * 0.88 + review * 0.48;
  const y = close
    ? 980
    : ladder
      ? 449
      : plan
        ? 124
        : 540 + top * 414 + review * 105;
  const age = t - start,
    show = ease(age / 0.35);
  const muted = dark ? "#bbbcbf" : "#53534e";
  return (
    <AbsoluteFill
      style={{
        background: dark ? "#202124" : paper,
        color: dark ? paper : ink,
      }}
    >
      <Phone x={left ? 535 : 1413} y={y} size={size}>
        {clips.map(([a, b, name]) => (
          <Sequence
            key={name}
            from={a * 30}
            durationInFrames={(b - a) * 30}
            name={name}
          >
            {name.endsWith(".png") ? (
              <Img src={staticFile(name)} style={full} />
            ) : (
              <Recording name={name} />
            )}
          </Sequence>
        ))}
      </Phone>
      <div style={{ position: "absolute", left: left ? 1065 : 110, top: 86 }}>
        <Mark dark={dark} />
      </div>
      <div
        style={{
          position: "absolute",
          left: left ? 1065 : 110,
          top: ladder ? 234 : 307,
          width: 788,
          opacity: show,
          transform: "translateY(" + (1 - show) * 16 + "px)",
        }}
      >
        <div style={{ fontSize: 33, color: muted, marginBottom: 37 }}>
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
                  opacity: ease((age - i * 0.32) / 0.35),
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
                        ease((age - i * 0.32) / 0.65),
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
                color: muted,
              }}
            >
              {note}
            </div>
          </>
        )}
      </div>
      <div
        style={{
          position: "absolute",
          bottom: 62,
          left: left ? 1065 : 110,
          fontSize: 27,
          color: muted,
        }}
      >
        Powered by CoinGecko API and Seeker
      </div>
    </AbsoluteFill>
  );
}
function Film() {
  const t = useCurrentFrame() / 30;
  return (
    <AbsoluteFill
      style={{
        fontFamily: "Rubik",
        background: paper,
        color: ink,
        letterSpacing: "-.025em",
        overflow: "hidden",
      }}
    >
      <Audio src={staticFile("score.wav")} volume={0.66} />
      {t < 7 ? (
        <Opening t={t} />
      ) : t < 75 ? (
        <Stage t={t} />
      ) : (
        <AbsoluteFill
          style={{
            alignItems: "center",
            justifyContent: "center",
            opacity: ease((t - 75) / 0.45),
          }}
        >
          <div style={{ transform: "scale(1.65)", marginBottom: 85 }}>
            <Mark />
          </div>
          <div style={{ fontSize: 116, letterSpacing: -6, fontWeight: 530 }}>
            Know your real exit.
          </div>
          <div style={{ fontSize: 43, marginTop: 52 }}>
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
    fps={30}
    width={1920}
    height={1080}
    durationInFrames={2400}
  />
));
