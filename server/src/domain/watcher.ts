import { mapWithConcurrency } from '../lib/http.ts';
import { DEMO_TOKENS } from './demo.ts';
import { getTokenOverviewsBatch, getTokenOverview, getTokenPools, getTopHolders, getUsdcPrice } from '../services/coingecko.ts';
import type { PushMessage } from '../services/fcm.ts';
import { buildExitLadder } from './ladder.ts';
import { getWalletTokens, type WalletToken } from '../services/solana.ts';
import type { PlanStore } from '../storage/plans.ts';

interface WatcherOptions {
  sendPushFn?: (message: PushMessage) => Promise<unknown>;
  nowMs?: number;
}

export async function runWatcherTick(store: PlanStore, { sendPushFn, nowMs = Date.now() }: WatcherOptions = {}) {
  const armedPlans = await store.listArmedPlans();
  if (armedPlans.length === 0) {
    if (sendPushFn) await deliverPending(store, nowMs, sendPushFn);
    return { checked: 0, triggered: 0 };
  }

  const usdcPrice = await getUsdcPrice();

  // Deduplicate CoinGecko market lookups by mint
  const uniqueMints = [...new Set(armedPlans.map((p) => p.mint))];
  const marketByMint = new Map<string, {
    overview: Awaited<ReturnType<typeof getTokenOverview>>;
    pools: Awaited<ReturnType<typeof getTokenPools>>;
    holders: Awaited<ReturnType<typeof getTopHolders>>;
    liquidityChange6hPct: number | null;
  }>();
  const batched = uniqueMints.length > 1 ? await getTokenOverviewsBatch(uniqueMints) : null;
  await mapWithConcurrency(uniqueMints, 3, async mint => {
    const [overview, pools, holders] = await Promise.all([
      batched?.get(mint) ?? getTokenOverview(mint),
      getTokenPools(mint),
      getTopHolders(mint),
    ]);
    const liquidityChange6hPct = pools.stale
      ? null
      : await store.recordLiquidity(pools.primaryPoolAddress, pools.primaryReserveUsd, nowMs);
    marketByMint.set(mint, { overview, pools, holders, liquidityChange6hPct });
  });

  // Deduplicate RPC balance lookups by owner
  const uniqueOwners = [...new Set(armedPlans.map((p) => p.owner))];
  const balancesByOwner = new Map<string, Map<string, WalletToken>>();
  await mapWithConcurrency(uniqueOwners, 3, async owner => {
    try {
      const tokens = await getWalletTokens(owner);
      balancesByOwner.set(owner, new Map(tokens.map((t) => [t.mint, t])));
    } catch {
      balancesByOwner.set(owner, new Map());
    }
  });

  let triggeredCount = 0;

  await mapWithConcurrency(armedPlans, 3, async plan => {
    const market = marketByMint.get(plan.mint);
    const bal = balancesByOwner.get(plan.owner)?.get(plan.mint);
    if (!market || !bal) return;

    // Only quote the 100% slice in watcher ticks to save 75% Jupiter quota
    const priceUsd = !market.overview.stale && market.overview.priceUsd > 0 &&
      Number.isFinite(market.overview.priceUsd) ? market.overview.priceUsd : null;
    const [slice100] = priceUsd === null ? [] : await buildExitLadder({
      inputMint: plan.mint,
      rawBalance: bal.rawBalance,
      decimals: bal.decimals,
      coinGeckoPriceUsd: priceUsd,
      usdcPriceUsd: usdcPrice,
      slices: [100],
    });

    const { alerts } = await store.recordObservation(plan.owner, plan.mint, plan.updatedAt, {
      symbol: market.overview.symbol || plan.mint.slice(0, 4),
      priceUsd,
      exitCost100Pct: slice100?.quoteAvailable ? slice100.exitCostPct : null,
      liquidityChange6hPct: market.liquidityChange6hPct,
      buys1h: market.pools.buys1h,
      sells1h: market.pools.sells1h,
      top10HoldersPct: market.holders.stale ? null : market.holders.top10HoldersPct,
    }, nowMs);

    triggeredCount += alerts.length;
  });

  if (sendPushFn) await deliverPending(store, nowMs, sendPushFn);
  return { checked: armedPlans.length, triggered: triggeredCount };
}

async function deliverPending(store: PlanStore, now: number, send: NonNullable<WatcherOptions['sendPushFn']>) {
  for (const { key, fcmToken, walletTag, alert, openSell } of await store.claimDeliveries(now)) {
    try {
      const result = await send({
        fcmToken, walletTag, alert, openSell,
        deepLink: openSell
          ? `exyt://sell?mint=${alert.mint}&pct=${alert.suggestedSellPct}&reason=${encodeURIComponent(alert.title)}`
          : 'exyt://alerts',
      });
      if (result && typeof result === 'object' && 'sent' in result && !result.sent) continue;
      await store.acknowledgeDelivery(key);
    } catch {
      console.warn('[watcher] Push delivery failed, retaining for bounded retry');
    }
  }
}

// Keep simulated balances separate from private plan history. Only record observed quotes.
export async function recordDemoTick(store: PlanStore, now: number) {
  const [prices, usdcPriceUsd] = await Promise.all([
    getTokenOverviewsBatch(DEMO_TOKENS.map(t => t.mint)), getUsdcPrice(),
  ]);
  for (const token of DEMO_TOKENS) {
    const market = prices.get(token.mint);
    if (!market || market.stale || market.priceUsd <= 0) continue;
    if (market.topPoolAddress && market.primaryReserveUsd !== null) {
      await store.recordLiquidity(market.topPoolAddress, market.primaryReserveUsd, now);
    }
    const [quote] = await buildExitLadder({
      inputMint: token.mint, rawBalance: token.rawBalance, decimals: token.decimals,
      coinGeckoPriceUsd: market.priceUsd, usdcPriceUsd, slices: [100],
    });
    if (quote.quoteAvailable && quote.exitCostPct !== null) {
      await store.recordDemoCost(token.mint, now, quote.exitCostPct);
    }
  }
}
