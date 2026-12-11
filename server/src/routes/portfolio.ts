import { Hono, type Context } from 'hono';
import { buildDemoAlerts, DEMO_TOKENS, findDemoToken, type DemoToken } from '../domain/demo.ts';
import { buildExitLadder } from '../domain/ladder.ts';
import { mapWithConcurrency } from '../lib/http.ts';
import { getTokenOverview, getTokenPools, getTokenSecurity, getTopHolders, getUsdcPrice } from '../services/coingecko.ts';
import { checkHasSgt, getWalletTokens, isValidSolanaAddress, type WalletToken } from '../services/solana.ts';
import type { PlanStore, StoredPlan } from '../storage/plans.ts';
import type { ApiEnv } from './context.ts';

export const portfolioRoutes = new Hono<ApiEnv>();

type PortfolioToken = WalletToken & Partial<Pick<DemoToken, 'fallbackName' | 'fallbackSymbol' | 'fallbackImageUrl'>>;
type DemoPlan = NonNullable<DemoToken['defaultPlan']> & { mint: string };

interface PositionOptions {
  store: PlanStore;
  usdcPrice: number;
  plan: StoredPlan | DemoPlan | null;
  hasActiveAlert: boolean | null;
  costHistory?: number[];
  isDemo?: boolean;
}

let demoCache: { expiresAt: number; payload: Awaited<ReturnType<typeof loadDemoPositions>> } | undefined;

function normalizeSymbol(raw: string | null, fallback: string) {
  const cleaned = String(raw || fallback || '').replace(/^\$+/, '').trim();
  return cleaned ? cleaned.toUpperCase() : String(fallback || 'TOKEN');
}

function buildDemoCostHistory(currentCostPct: number) {
  const end = Math.max(0.1, Number(currentCostPct || 0));
  const factors = [0.46, 0.50, 0.48, 0.54, 0.61, 0.59, 0.67, 0.72, 0.78, 0.85, 0.93, 1.0];
  return factors.map((f) => Math.round(end * f * 10) / 10);
}

function getLiquidityChange(store: PlanStore, pools: Awaited<ReturnType<typeof getTokenPools>>) {
  if (pools.stale || !pools.primaryPoolAddress || pools.primaryReserveUsd === null) return null;
  return store.getLiquidityChange(pools.primaryPoolAddress, pools.primaryReserveUsd);
}

async function enrichPosition(
  tok: PortfolioToken,
  { store, usdcPrice, plan, hasActiveAlert, costHistory = [], isDemo = false }: PositionOptions,
) {
  const overviewRequest = getTokenOverview(tok.mint);
  const [overview, pools, holders, ladder] = await Promise.all([
    overviewRequest,
    getTokenPools(tok.mint),
    getTopHolders(tok.mint),
    overviewRequest.then((ov) =>
      buildExitLadder({
        inputMint: tok.mint,
        rawBalance: tok.rawBalance,
        decimals: tok.decimals,
        coinGeckoPriceUsd: ov.priceUsd,
        usdcPriceUsd: usdcPrice,
        slices: [100],
      }),
    ),
  ]);
  const poolAddress = pools.primaryPoolAddress || overview.topPoolAddress;
  const [security, liquidityChange6hPct] = await Promise.all([
    getTokenSecurity(tok.mint, poolAddress),
    getLiquidityChange(store, pools),
  ]);
  const coinGeckoValueUsd = Math.round(tok.uiAmount * overview.priceUsd * 100) / 100;
  const slice100 = ladder[ladder.length - 1];
  const exitCost100Pct = slice100?.exitCostPct ?? 0;
  const history = costHistory.length >= 2
    ? costHistory
    : isDemo
      ? buildDemoCostHistory(exitCost100Pct)
      : [];

  return {
    mint: tok.mint,
    symbol: normalizeSymbol(overview.symbol, tok.fallbackSymbol || tok.mint.slice(0, 4)),
    name: overview.name || tok.fallbackName || overview.symbol || tok.mint.slice(0, 6),
    imageUrl: overview.imageUrl || tok.fallbackImageUrl || null,
    decimals: tok.decimals,
    rawBalance: tok.rawBalance,
    balanceTokens: tok.uiAmount,
    coinGeckoPriceUsd: overview.priceUsd,
    coinGeckoValueUsd,
    exitProceedsUsd: slice100?.proceedsUsd ?? 0,
    exitCost100Pct,
    poolLiquidityUsd: pools.poolLiquidityUsd || overview.reserveUsd,
    liquidityChange6hPct,
    buys1h: pools.buys1h,
    sells1h: pools.sells1h,
    top10HoldersPct: holders.top10HoldersPct ?? security.top10FromInfo ?? 0,
    security: {
      mintAuthorityActive: security.mintAuthorityActive,
      freezeAuthorityActive: security.freezeAuthorityActive,
      isHoneypot: security.isHoneypot,
      gtScore: security.gtScore,
    },
    ladder,
    exitCostHistory24h: history,
    stale: overview.stale || pools.stale,
    hasActiveAlert: hasActiveAlert ?? (exitCost100Pct >= 6),
    plan: plan || null,
  };
}

async function handlePositions(c: Context<ApiEnv>) {
  const store = c.env.store;
  const owner = c.req.query('owner') || '';
  if (!isValidSolanaAddress(owner)) {
    return c.json({ error: 'Valid ?owner= Solana address is required' }, 400);
  }

  const [tokens, hasSgt, usdcPrice] = await Promise.all([
    getWalletTokens(owner),
    checkHasSgt(owner),
    getUsdcPrice(),
  ]);

  const [plans, ownerAlerts] = await Promise.all([store.getPlansForOwner(owner), store.getAlerts(owner)]);
  const ownerPlans = new Map(plans.map((plan) => [plan.mint, plan]));
  const recentAlertMints = new Set(
    ownerAlerts.filter((a) => Date.now() - (a.ts || 0) < 6 * 3600_000).map((a) => a.mint),
  );

  const positions = await mapWithConcurrency(tokens.slice(0, 20), 4, async (tok) =>
    enrichPosition(tok, {
      store,
      usdcPrice,
      plan: ownerPlans.get(tok.mint) || null,
      hasActiveAlert: recentAlertMints.has(tok.mint),
      costHistory: (await store.getCostHistory(owner, tok.mint)).map((h) => h.costPct),
      isDemo: false,
    }),
  );

  positions.sort((a, b) => (b.exitCost100Pct || 0) - (a.exitCost100Pct || 0));

  return c.json({
    owner,
    hasSgt,
    fetchedAt: Date.now(),
    positions,
    attribution: 'Data by CoinGecko API',
  });
}

async function loadDemoPositions(store: PlanStore) {
  const usdcPrice = await getUsdcPrice();
  const positions = await mapWithConcurrency(DEMO_TOKENS, 3, (tok) =>
    enrichPosition(tok, {
      store,
      usdcPrice,
      plan: tok.defaultPlan ? { mint: tok.mint, ...tok.defaultPlan } : null,
      hasActiveAlert: null,
      isDemo: true,
    }),
  );

  positions.sort((a, b) => (b.exitCost100Pct || 0) - (a.exitCost100Pct || 0));
  const alerts = buildDemoAlerts(positions);
  return {
    owner: 'demo',
    demo: true,
    hasSgt: true,
    fetchedAt: Date.now(),
    positions,
    alerts,
    attribution: 'Data by CoinGecko API',
  };
}

async function handleDemoPositions(c: Context<ApiEnv>) {
  if (demoCache && Date.now() < demoCache.expiresAt) {
    return c.json(demoCache.payload);
  }

  const payload = await loadDemoPositions(c.env.store);
  demoCache = { expiresAt: Date.now() + 30_000, payload };
  return c.json(payload);
}

async function handleTokenDetail(c: Context<ApiEnv, '/token/:mint'>) {
  const store = c.env.store;
  const mint = c.req.param('mint');
  const owner = c.req.query('owner') || '';
  const isDemo = c.req.query('demo') === '1';
  if (!isValidSolanaAddress(mint)) {
    return c.json({ error: 'Invalid token mint address' }, 400);
  }

  const [overview, pools, holders, usdcPrice] = await Promise.all([
    getTokenOverview(mint),
    getTokenPools(mint),
    getTopHolders(mint),
    getUsdcPrice(),
  ]);
  const poolAddress = pools.primaryPoolAddress || overview.topPoolAddress;
  const [security, liquidityChange6hPct] = await Promise.all([
    getTokenSecurity(mint, poolAddress),
    getLiquidityChange(store, pools),
  ]);

  let tokenBalance: Omit<WalletToken, 'mint'> | null = null;
  let demoToken = null;
  if (isValidSolanaAddress(owner)) {
    const tokens = await getWalletTokens(owner);
    tokenBalance = tokens.find((t) => t.mint === mint) || null;
  } else if (isDemo) {
    demoToken = findDemoToken(mint);
    if (demoToken) {
      tokenBalance = {
        rawBalance: demoToken.rawBalance,
        decimals: demoToken.decimals,
        uiAmount: demoToken.uiAmount,
      };
    }
  }

  const ladder = tokenBalance
    ? await buildExitLadder({
        inputMint: mint,
        rawBalance: tokenBalance.rawBalance,
        decimals: tokenBalance.decimals,
        coinGeckoPriceUsd: overview.priceUsd,
        usdcPriceUsd: usdcPrice,
      })
    : [];

  const cost100 = ladder[ladder.length - 1]?.exitCostPct ?? 0;
  const history = isValidSolanaAddress(owner)
    ? (await store.getCostHistory(owner, mint)).map((h) => h.costPct)
    : isDemo
      ? buildDemoCostHistory(cost100)
      : [];

  return c.json({
    mint,
    symbol: normalizeSymbol(overview.symbol, demoToken?.fallbackSymbol || mint.slice(0, 4)),
    name: overview.name || demoToken?.fallbackName || overview.symbol || mint.slice(0, 6),
    imageUrl: overview.imageUrl || demoToken?.fallbackImageUrl || null,
    coinGeckoPriceUsd: overview.priceUsd,
    balanceTokens: tokenBalance?.uiAmount ?? 0,
    rawBalance: tokenBalance?.rawBalance ?? '0',
    decimals: tokenBalance?.decimals ?? 6,
    poolLiquidityUsd: pools.poolLiquidityUsd || overview.reserveUsd,
    liquidityChange6hPct,
    buys1h: pools.buys1h,
    sells1h: pools.sells1h,
    top10HoldersPct: holders.top10HoldersPct ?? security.top10FromInfo,
    security: {
      mintAuthorityActive: security.mintAuthorityActive,
      freezeAuthorityActive: security.freezeAuthorityActive,
      isHoneypot: security.isHoneypot,
      gtScore: security.gtScore,
    },
    ladder,
    exitCostHistory24h: history,
    plan: isValidSolanaAddress(owner)
      ? await store.getPlan(owner, mint)
      : demoToken?.defaultPlan
        ? { mint, ...demoToken.defaultPlan }
        : null,
    stale: overview.stale || pools.stale,
    attribution: 'Data by CoinGecko API',
  });
}

portfolioRoutes.get('/positions', handlePositions);
portfolioRoutes.get('/demo/positions', handleDemoPositions);
portfolioRoutes.get('/token/:mint', handleTokenDetail);
