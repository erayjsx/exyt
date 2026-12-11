import { getTokenOverview, getTokenPools, getTopHolders, getUsdcPrice } from '../services/coingecko.ts';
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
  if (armedPlans.length === 0) return { checked: 0, triggered: 0 };

  const usdcPrice = await getUsdcPrice();

  // Deduplicate CoinGecko market lookups by mint
  const uniqueMints = [...new Set(armedPlans.map((p) => p.mint))];
  const marketByMint = new Map<string, {
    overview: Awaited<ReturnType<typeof getTokenOverview>>;
    pools: Awaited<ReturnType<typeof getTokenPools>>;
    holders: Awaited<ReturnType<typeof getTopHolders>>;
    liquidityChange6hPct: number | null;
  }>();
  for (const mint of uniqueMints) {
    const [overview, pools, holders] = await Promise.all([
      getTokenOverview(mint),
      getTokenPools(mint),
      getTopHolders(mint),
    ]);
    const liquidityChange6hPct = pools.stale
      ? null
      : await store.recordLiquidity(pools.primaryPoolAddress, pools.primaryReserveUsd, nowMs);
    marketByMint.set(mint, { overview, pools, holders, liquidityChange6hPct });
  }

  // Deduplicate RPC balance lookups by owner
  const uniqueOwners = [...new Set(armedPlans.map((p) => p.owner))];
  const balancesByOwner = new Map<string, Map<string, WalletToken>>();
  for (const owner of uniqueOwners) {
    try {
      const tokens = await getWalletTokens(owner);
      balancesByOwner.set(owner, new Map(tokens.map((t) => [t.mint, t])));
    } catch {
      balancesByOwner.set(owner, new Map());
    }
  }

  let triggeredCount = 0;

  for (const plan of armedPlans) {
    const market = marketByMint.get(plan.mint);
    const bal = balancesByOwner.get(plan.owner)?.get(plan.mint);
    if (!market || !bal) continue;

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

    const { alerts, fcmToken } = await store.recordObservation(plan.owner, plan.mint, plan.updatedAt, {
      symbol: market.overview.symbol || plan.mint.slice(0, 4),
      priceUsd,
      exitCost100Pct: slice100?.quoteAvailable ? slice100.exitCostPct : null,
      liquidityChange6hPct: market.liquidityChange6hPct,
      buys1h: market.pools.buys1h,
      sells1h: market.pools.sells1h,
      top10HoldersPct: market.holders.stale ? null : market.holders.top10HoldersPct,
    }, nowMs);

    triggeredCount += alerts.length;
    if (!fcmToken || !sendPushFn) continue;
    for (const alert of alerts) {
      try {
        const openSell = plan.triggerMode === 'AlertAndSell';
        await sendPushFn({
          fcmToken,
          alert,
          deepLink: openSell
            ? `exyt://sell?mint=${plan.mint}&pct=${alert.suggestedSellPct}&reason=${encodeURIComponent(alert.title)}`
            : 'exyt://alerts',
          openSell,
        });
      } catch (error) {
        console.error('[watcher] push failed:', error instanceof Error ? error.message : String(error));
      }
    }
  }

  return { checked: armedPlans.length, triggered: triggeredCount };
}
