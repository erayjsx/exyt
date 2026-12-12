# exyt

**Know your real exit before liquidity fades.**

[Download signed APK](https://github.com/erayjsx/exyt/releases/download/v1.2.6/app-release.apk) · [Watch on YouTube (40s)](https://youtu.be/_y6QAxoTxCY) · [Project site](https://exyt.erayjs.com/) · [Release notes](https://github.com/erayjsx/exyt/releases/tag/v1.2.6)

exyt compares the spot value of your Solana tokens with the estimated USDC you could receive by selling them. Choose a sale size, monitor liquidity and review the latest order before signing. No server-side automatic sales.

## Try it on Android

1. Install the release APK and connect an MWA-compatible wallet. An unfunded wallet works for verification.
2. Open **Profile → Verify wallet** and approve the sign-in message for `exyt.erayjs.com`. This unlocks private alerts and plans. No funds move.
3. Choose **Explore demo wallet** from onboarding or switch wallets. Compare 10%, 25%, 50% and 100% of SAMO. Demo balances, SKR benefits, threshold events and sales are simulated. Quotes use market data and the chart uses measured snapshots for the original demo balance. Refresh to reset demo holdings.
4. For real alerts, switch back to your wallet, enable notifications and save a plan. A notification opens the sale review or alerts tab. Live swaps use **mainnet** and require a separate wallet approval.

- **Live API:** `https://exyt.erayjs.com/api` (`GET /health`)
- **Platform:** Native Android (Kotlin + Jetpack Compose + Material 3)
- **Backend:** Cloudflare Workers + Hono + TypeScript + Durable Objects (SQLite) + 5-minute Cron Trigger
- **Package ID:** `app.exitplan.mobile`

---

## Wallet domain compatibility

v1.2.6 uses `exyt.erayjs.com` for wallet identity and `https://exyt.erayjs.com/api` for requests. Solflare sign-in was verified on a physical Android phone with the signed v1.2.6 APK. Older builds and the recorded walkthrough use `exyt-api.erayjs.workers.dev`. The two hosts share plans and notification registrations. Each host verifies its own sign-in challenges and sessions.

## Try the phone features without funds

- **Profile → Test push delivery** sends a fixed sample through the live Worker and Firebase to this installation. Allow notifications. Tap the notification to open a simulated 25% SAMO sale. The preview does not save the device token or create a plan. Delivery is rate limited to two requests per minute per device and IP.
- **Profile → Add home screen widget** requests a 4×2 widget. If your launcher blocks pinning or no widget appears, long press the home screen and select **Widgets → exyt**. The widget starts with demo balances. It shows the USD exit estimate, spot comparison, quote coverage, largest exit cost and fetch time. Tap the refresh icon for another snapshot or the linked CoinGecko logo to visit the data source. If any quoted position lacks a spot price, the widget keeps the proceeds estimate and hides the incomplete comparison. Android schedules background updates about every 30 minutes and can defer them.
- **Profile → Show my balances on widget** opts all installed exyt widgets into the connected wallet. Anyone who can see your home screen can see these estimates. Select **Hide balances on widget** or disconnect to return to demo mode. No wallet session or plan data is sent by the widget.

## Why exyt?

In the recorded demo, the SAMO balance was worth **$7,713.22** at spot. A quote for selling the full balance estimated **$6,835.56** in proceeds, a gap of **$877.66 (11.4%)**. A quarter of the balance had a smaller gap of 3.3%. These estimates change with market conditions.

`exyt` solves this in four steps:

1. **Estimate exit proceeds:** The portfolio summarizes available quotes for up to 20 eligible tokens, prioritizing verified armed plans. Token detail compares estimated proceeds with CoinGecko spot value across a 10% / 25% / 50% / 100% exit ladder.
2. **Inspect onchain safety:** Live pool liquidity, 6h liquidity reserve delta, 1h buy/sell pressure, top-10 holder concentration, and mint/freeze/honeypot flags.
3. **Arm an exit plan:** Configure max exit cost (%), 6h liquidity drop (%), whale concentration alerts, and take-profit ladder steps with a 1-hour per-rule cooldown.
4. **Act from the lock screen:** High-priority FCM alerts open `exyt://sell?mint=...&pct=...&reason=...` pre-filled for review of the final order and wallet confirmation, followed by 1-tap Solscan verification.

---

## How CoinGecko API is Used

[CoinGecko API](https://www.coingecko.com/en/api) supplies spot prices, pool reserves, holder data and token metadata. exyt compares spot value with size-specific swap quotes. The Worker keeps provider keys out of the APK.

| CoinGecko Endpoint | Purpose in `exyt` |
| --- | --- |
| `GET /onchain/networks/solana/tokens/multi/{mints}?include=top_pools` | Batched portfolio pricing and pool discovery |
| `GET /onchain/networks/solana/tokens/{mint}?include=top_pools` | Live spot reference price, token metadata, official token logos (`image_url`), and primary pool discovery |
| `GET /onchain/networks/solana/tokens/{mint}/pools` | Aggregate USD pool liquidity, 1h buy/sell transaction counts, and primary pool reserve tracking |
| `GET /onchain/networks/solana/tokens/{mint}/top_holders` | Top-10 holder concentration percentage and whale risk checks |
| `GET /onchain/networks/solana/pools/{pool}/info` | Mint authority, freeze authority, honeypot flag, and GT safety score powering the `Risky` badge |
| `GET /simple/price?ids=usd-coin&vs_currencies=usd` | USDC/USD reference rate for converting swap quotes into USD exit proceeds |

> **Transparency on historical series:** Both the **24h exit cost chart** and the **6h USD liquidity reserve baseline** are recorded by `exyt`'s own 5-minute Cloudflare Cron watcher in Durable Object SQLite (`PlanStorage`) — they are not fetched from a CoinGecko history endpoint.

---

## How Solana Mobile is Used

- **Seeker Connect & MWA 2.0 (`com.solanamobile:seeker-connect`):** Connects directly on `solana:mainnet` to Seeker Seed Vault Wallet (as well as MWA-compatible wallets such as Solflare and Phantom), restores sessions across cold starts (`isRestored` race guard), and signs unsigned swap transactions via `signTransactions` without premature broadcast.
- **Sign-In With Solana (SIWS):** Private plans, alerts and wallet history require an owner session. Write endpoints (`PUT /plans/:mint`, `DELETE /plans/:mint`, `POST /devices`) require a single-use server nonce verified with `@solana/wallet-standard-util`, issuing a 30-minute authenticated session. When it expires, exyt clears private session data and prompts you to verify again. The server checks active plans every five minutes. Android filters delayed alerts by wallet and clears notifications on disconnect.
- **Transaction Integrity Guard:** Before submitting any signed transaction to `/execute`, Android verifies (`SwapTransaction.kt`) that the signed transaction's message bytes match the unsigned quote bytes, enforces quote expiry (`expireAt`), excludes RFQ routes (`jupiterz`), and preserves `lastValidBlockHeight`.
- **Seeker Genesis Token (SGT):** Verified server-side via the official `@solana-mobile/skr-genesis-token` and `@solana/kit` packages (`GET /positions` returns `hasSgt`). Verified Genesis holders or wallets with at least 100 SKR by default unlock unlimited armed exit plans (standard wallets receive 2 free plans).
- **Lock-screen alerts:** Backend dispatches data-only high-priority FCM HTTP v1 pushes; `ExitPlanMessagingService` renders a public lock-screen notification with a `"Sell X% SYMBOL"` action opening `exyt://sell?...` directly into `SellScreen`.
- **Live Demo Mode for Judges:** Anyone without a funded wallet can tap **Explore demo wallet** on onboarding (or switch anytime in the **Wallets** sheet) to load live CoinGecko Pro + DEX exit quotes on 5 real Solana Mainnet memecoins (`GET /demo/positions`) and test simulated sells, plans, and lock-screen notifications.

---

## Architecture

```mermaid
flowchart LR
    App["Android App (Kotlin + Compose)\nSeeker Connect · MWA · SIWS · FCM"]
    Worker["Cloudflare Worker (Hono + TS)\nexyt.erayjs.com"]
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
  - `test/` — 36 automated unit and integration tests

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
- By default, both debug and release builds connect to `https://exyt.erayjs.com/api`. You can override the API URL at build time (`-PapiBaseUrl=http://10.0.2.2:3000`) or in debug builds inside **Profile → Backend API**.

Run Android unit tests, lint and build the debug APK from the repository root.

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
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

## Screenshots

| Portfolio | Home screen widget | Review a sale |
| --- | --- | --- |
| ![Holdings](docs/screenshots/02-home.png) | ![Android widget showing estimated proceeds and exit cost](docs/screenshots/09-widget.png) | ![Sale](docs/screenshots/04-sell.png) |

## Data limits and verification

Missing quotes are excluded from portfolio totals. A quote estimates proceeds. The final amount can change. The review shows the expected and minimum USDC amounts from the order being signed. If a quote expires, review a fresh one. Missing authority fields remain unknown.

The watcher collects five-minute observations for armed plans and the demo portfolio. Charts need two measurements. A six-hour comparison needs a measured baseline for the same pool. Signed sales are submitted once. If the result is unclear, check wallet activity before trying again. A failed push can be retried on the next two ticks while the plan is unchanged.

On a physical Android 15 phone, the v1.2.0 widget loaded five demo quotes, refreshed and opened exyt. A test sent via the deployed Worker and FCM arrived with the app in the background and opened the simulated sale review.

The [40-second Android walkthrough](https://youtu.be/_y6QAxoTxCY) combines emulator footage with redacted exyt screens from a physical Android phone. At 0:08, the phone shows the sign-in flow and verified status after signing in Solflare with v1.2.2. At 0:16, the walkthrough switches to demo holdings. At 0:30, a Firebase test notification opens a simulated sale of 25% of the SAMO balance. No market trigger or mainnet trade occurs.

[Direct MP4](https://exyt.erayjs.com/exyt-demo.mp4) · [English captions](https://exyt.erayjs.com/exyt.en.vtt) · [Video production notes](tools/remotion/README.md)

The [Android identity file](https://exyt.erayjs.com/.well-known/assetlinks.json) must match the signing certificate. If you fork the app, configure your own domain in Android and the Worker, replace the certificate fingerprint and publish the matching assets.

## Built Since December 1, 2026

All Android Jetpack Compose screens, MWA / SIWS / SGT wallet integration, FCM lock-screen alert pipeline, Cloudflare Workers + Durable Objects SQLite backend, CoinGecko Pro onchain data pipeline, and test suites (36 backend tests and 24 Android unit tests) were built fresh for the December 2026 Superteam Long Tail track.
