# exyt

**Know your real exit before liquidity fades.**

`exyt` is a native Android Solana Mobile app built for the Superteam **"Long Tail: Seeker Mobile Apps with CoinGecko Data"** track. It shows memecoin holders what they would *actually* receive if they sold right now (live DEX sell quotes vs. CoinGecko spot value), monitors thin-pool liquidity and contract risk every 5 minutes, alerts them on the lock screen when exit thresholds breach, and lets them execute a 1-tap swap signed in Seeker Wallet.

- **Live API:** `https://exyt-api.erayjs.workers.dev` (`GET /health`)
- **Platform:** Native Android (Kotlin + Jetpack Compose + Material 3)
- **Backend:** Cloudflare Workers + Hono + TypeScript + Durable Objects (SQLite) + 5-minute Cron Trigger
- **Package ID:** `app.exitplan.mobile`

---

## Why exyt?

Portfolio apps show CoinGecko spot value — e.g. **$7,677** — even when selling 100% of a thin-pool memecoin would actually yield **$6,759 (−12.0% real exit cost)**. Worse, liquidity often drains overnight while your phone is locked.

`exyt` solves this in four steps:

1. **See true exit proceeds:** Every holding displays its real sell proceeds and full-exit slippage cost alongside CoinGecko spot value, plus a 10% / 25% / 50% / 100% exit ladder.
2. **Inspect onchain safety:** Live pool liquidity, 6h liquidity reserve delta, 1h buy/sell pressure, top-10 holder concentration, and mint/freeze/honeypot flags.
3. **Arm an exit plan:** Configure max exit cost (%), 6h liquidity drop (%), whale concentration alerts, and take-profit ladder steps with a 1-hour per-rule cooldown.
4. **Act from the lock screen:** High-priority FCM alerts open `exyt://sell?mint=...&pct=...&reason=...` pre-filled for a single Seeker Wallet confirmation, followed by 1-tap Solscan verification.

---

## How CoinGecko API is Used

All market, liquidity, holder, and contract safety intelligence is powered by the **CoinGecko Onchain (Pro) API**, with visible **"Data by CoinGecko API"** attribution across every data screen and chart.

| CoinGecko Endpoint | Purpose in `exyt` |
| --- | --- |
| `GET /onchain/networks/solana/tokens/{mint}?include=top_pools` | Live spot reference price, token metadata, official token logos (`image_url`), and primary pool discovery |
| `GET /onchain/networks/solana/tokens/{mint}/pools` | Aggregate USD pool liquidity, 1h buy/sell transaction counts, and primary pool reserve tracking |
| `GET /onchain/networks/solana/tokens/{mint}/top_holders` | Top-10 holder concentration percentage and whale risk checks |
| `GET /onchain/networks/solana/pools/{pool}/info` | Mint authority, freeze authority, honeypot flag, and GT safety score powering the `Risky` badge |
| `GET /simple/price?ids=usd-coin&vs_currencies=usd` | Exact USDC/USD reference rate for converting swap quotes into USD exit proceeds |

> **Transparency on historical series:** Both the **24h exit cost chart** and the **6h USD liquidity reserve baseline** are recorded by `exyt`'s own 5-minute Cloudflare Cron watcher in Durable Object SQLite (`PlanStorage`) — they are not fetched from a CoinGecko history endpoint.

---

## How Solana Mobile is Used

- **Seeker Connect & MWA 2.0 (`com.solanamobile:seeker-connect`):** Connects directly on `solana:mainnet` to Seeker Seed Vault Wallet (as well as MWA-compatible wallets such as Solflare and Phantom), restores sessions across cold starts (`isRestored` race guard), and signs unsigned swap transactions via `signTransactions` without premature broadcast.
- **Sign-In With Solana (SIWS):** Write endpoints (`PUT /plans/:mint`, `DELETE /plans/:mint`, `POST /devices`) require a single-use server nonce verified with `@solana/wallet-standard-util`, issuing a 30-minute authenticated session.
- **Transaction Integrity Guard:** Before submitting any signed transaction to `/execute`, Android verifies (`SwapTransaction.kt`) that the signed transaction's message bytes match the unsigned quote bytes, enforces quote expiry (`expireAt`), excludes RFQ routes (`jupiterz`), and preserves `lastValidBlockHeight`.
- **Seeker Genesis Token (SGT):** Verified server-side via the official `@solana-mobile/skr-genesis-token` and `@solana/kit` packages (`GET /positions` returns `hasSgt`). Verified Genesis holders unlock unlimited armed exit plans (standard wallets receive 2 free plans).
- **Lock-Screen Push to 1-Tap Sell:** Backend dispatches data-only high-priority FCM HTTP v1 pushes; `ExitPlanMessagingService` renders a public lock-screen notification with a `"Sell X% SYMBOL"` action opening `exyt://sell?...` directly into `SellScreen`.
- **Live Demo Mode for Judges:** Anyone without a funded wallet can tap **Explore demo wallet** on onboarding (or switch anytime in the **Wallets** sheet) to load live CoinGecko Pro + DEX exit quotes on 5 real Solana Mainnet memecoins (`GET /demo/positions`) and test simulated sells, plans, and lock-screen notifications.

---

## Architecture

```mermaid
flowchart LR
    App["Android App (Kotlin + Compose)\nSeeker Connect · MWA · SIWS · FCM"]
    Worker["Cloudflare Worker (Hono + TS)\nexyt-api.erayjs.workers.dev"]
    DO["Durable Object (SQLite)\nPlans · Alerts · Devices · Cost History"]
    Cron["Cloudflare Cron (*/5 min)\nWatcher & Rule Engine"]
    CG["CoinGecko Pro Onchain API\nPrices · Pools · Holders · Security"]
    Jup["Jupiter Swap v2\n/order & /execute"]
    RPC["Solana Mainnet RPC\nSPL / Token-2022 · SGT"]
    FCM["Firebase Cloud Messaging\nHTTP v1 Data Push"]

    App <-->|HTTPS JSON + SIWS| Worker
    Worker <--> DO
    Cron --> DO
    Cron --> CG
    Cron --> Jup
    Cron --> FCM
    FCM -->|exyt://sell deep link| App
    Worker --> CG
    Worker --> Jup
    Worker --> RPC
```

### Repository Structure

- `app/` — Native Android app (`app.exitplan.mobile`)
  - `MainActivity.kt`, `MainViewModel.kt` — Deep links (`exyt://sell`), notification permission, `SeekerConnect` session & signing
  - `data/` — `ExitPlanApi.kt`, `BackendConfig.kt`, `SwapTransaction.kt`
  - `push/` — `ExitPlanMessagingService.kt`, `ExitPlanNotifications.kt`
  - `ui/` — `OnboardingScreen`, `HoldingsScreen`, `TokenScreen`, `PlanScreen`, `SellScreen`, `SaleStatusSheet`, `AlertsScreen`, `ProfileScreen`, `LiquidGlassTabBar`, `AuroraBackdrop`, `InAppBrowser`
- `server/` — Cloudflare Workers TypeScript backend (`exyt-api`)
  - `src/index.ts`, `src/app.ts`, `src/routes/` — HTTP endpoints & Cron entry point
  - `src/services/` — CoinGecko Pro, Jupiter Swap v2, Solana RPC + SGT, SIWS auth, FCM HTTP v1
  - `src/domain/` — Exit ladder math, rule evaluation, 5-minute watcher
  - `src/storage/` — Durable Object SQLite persistence (`PlanStorage`)
  - `test/` — 18 automated unit & integration tests

---

## Setup & Running Locally

### 1. Backend (`server/`)

Requires Node.js 22.19+. Copy `server/.env.example` to `server/.env` (or `.dev.vars`) and fill in your keys:

```bash
cd server
npm ci
npm run typecheck
npm test
npm run dev
```

For production Cloudflare Workers deployment:

```bash
cd server
npx wrangler secret put COINGECKO_API_KEY
npx wrangler secret put JUPITER_API_KEY
npx wrangler secret put AUTH_SECRET
npx wrangler secret put FIREBASE_SERVICE_ACCOUNT_JSON
npm run deploy
```

See [server/README.md](server/README.md) for full backend & cron testing instructions.

### 2. Android App (`app/`)

- Optional Firebase push config: place your `google-services.json` at `app/google-services.json` (gitignored; debug builds still compile without it).
- By default, both debug and release builds connect to `https://exyt-api.erayjs.workers.dev`. You can override the API URL at build time (`-PapiBaseUrl=http://10.0.2.2:3000`) or at runtime inside **Profile → Backend API**.

Build debug APK:

```bash
./gradlew :app:assembleDebug
```

Build a release-signed APK (using an external keystore outside the repository):

```bash
EXYT_STORE_FILE="$HOME/.keystores/exyt-release.jks" \
EXYT_STORE_PASSWORD="..." \
EXYT_KEY_ALIAS="exyt" \
EXYT_KEY_PASSWORD="..." \
./gradlew :app:assembleRelease
```

Verify the release signature:

```bash
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

---

## Demo & Screenshots

- **3-Minute Demo Video:** *(link to be added before final submission)*
- **Signed Release APK:** Download `app-release.apk` from [GitHub Releases](../../releases)

| Onboarding | Holdings | Token Detail | Sell Quote | Confirmation |
| :---: | :---: | :---: | :---: | :---: |
| ![Onboarding](docs/screenshots/01-onboarding.png) | ![Holdings](docs/screenshots/02-home.png) | ![Token Detail](docs/screenshots/03-token-detail.png) | ![Sell](docs/screenshots/04-sell.png) | ![Confirmed](docs/screenshots/05-sale-confirmed.png) |

---

## Built Since December 1, 2026

All Android Jetpack Compose screens, MWA / SIWS / SGT wallet integration, FCM lock-screen alert pipeline, Cloudflare Workers + Durable Objects SQLite backend, CoinGecko Pro onchain data pipeline, and test suites (`18/18` passing) were built fresh for the December 2026 Superteam Long Tail track.
