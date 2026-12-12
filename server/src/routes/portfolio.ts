import { Hono, type Context } from 'hono';
import { getAuthenticatedWallet } from '../services/wallet-auth.ts';
import { config } from '../config.ts';
import { buildDemoAlerts, DEMO_TOKENS, findDemoToken, type DemoToken } from '../domain/demo.ts';
import { buildExitLadder } from '../domain/ladder.ts';
import { mapWithConcurrency } from '../lib/http.ts';
import {
  getTokenOverview,
  getTokenOverviewsBatch,
  getTokenPools,
  getTokenSecurity,
  getTopHolders,
  getUsdcPrice,
  type TokenOverviewResult,
} from '../services/coingecko.ts';
import {
  checkHasSgt,
  getSkrBalance,
  getWalletTokens,
  hasUnlimitedPlanAccess,
  isValidSolanaAddress,
  resolveSkrDomainForAddress,
  type WalletToken,
} from '../services/solana.ts';
import type { PlanStore, StoredPlan } from '../storage/plans.ts';
import type { ApiEnv } from './context.ts';

export const portfolioRoutes = new Hono<ApiEnv>();

type PortfolioToken = WalletToken & Partial<Pick<DemoToken, 'fallbackName' | 'fallbackSymbol' | 'fallbackImageUrl'>>;
type DemoPlan = NonNullable<DemoToken['defaultPlan']> & { mint: string };

interface PositionOptions {
  store: PlanStore;
  usdcPrice: number;
  overview: TokenOverviewResult;
  plan: StoredPlan | DemoPlan | null;
  hasActiveAlert: boolean | null;
  costHistory?: { ts: number; costPct: number }[];
}

const DEMO_FRESH_TTL_MS = 60_000;
const DEMO_STALE_TTL_MS = 5 * 60_000;
let demoCache: { freshUntil: number; staleUntil: number; payload: Awaited<ReturnType<typeof loadDemoPositions>> } | undefined;
let demoRefreshInFlight: Promise<Awaited<ReturnType<typeof loadDemoPositions>>> | undefined;

function normalizeSymbol(raw: string | null, fallback: string) {
  const cleaned = String(raw || fallback || '').replace(/^\$+/, '').trim();
  return cleaned ? cleaned.toUpperCase() : String(fallback || 'TOKEN');
}

function getLiquidityChange(store: PlanStore, pools: Awaited<ReturnType<typeof getTokenPools>>) {
  if (pools.stale || !pools.primaryPoolAddress || pools.primaryReserveUsd === null) return null;
  return store.getLiquidityChange(pools.primaryPoolAddress, pools.primaryReserveUsd);
}

async function enrichPosition(
  tok: PortfolioToken,
  { store, usdcPrice, overview, plan, hasActiveAlert, costHistory = [] }: PositionOptions,
) {
  const [ladder, security, liquidityChange6hPct] = await Promise.all([
    buildExitLadder({
      inputMint: tok.mint,
      rawBalance: tok.rawBalance,
      decimals: tok.decimals,
      coinGeckoPriceUsd: overview.stale ? 0 : overview.priceUsd,
      usdcPriceUsd: usdcPrice,
      slices: [100],
    }),
    getTokenSecurity(tok.mint, overview.topPoolAddress),
    overview.stale || !overview.topPoolAddress
      ? null
      : store.getLiquidityChange(overview.topPoolAddress, overview.primaryReserveUsd),
  ]);
  const coinGeckoValueUsd = Math.round(tok.uiAmount * overview.priceUsd * 100) / 100;
  const slice100 = ladder[ladder.length - 1];
  const exitCost100Pct = slice100?.quoteAvailable ? slice100.exitCostPct : null;
  const history = costHistory.filter(point => point.ts >= Date.now() - 86400000);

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
    poolLiquidityUsd: overview.reserveUsd,
    liquidityChange6hPct,
    buys1h: overview.buys1h,
    sells1h: overview.sells1h,
    top10HoldersPct: security.top10FromInfo,
    security: {
      mintAuthorityActive: security.mintAuthorityActive,
      freezeAuthorityActive: security.freezeAuthorityActive,
      isHoneypot: security.isHoneypot,
      gtScore: security.gtScore,
    },
    ladder,
    history,
    exitCostHistory24h: history.map(point => point.costPct),
    stale: overview.stale,
    hasActiveAlert: hasActiveAlert ?? (exitCost100Pct !== null && exitCost100Pct >= 6),
    plan: plan || null,
  };
}

async function handlePositions(c: Context<ApiEnv>) {
  const store = c.env.store;
  const owner = c.req.query('owner') || '';
  if (!isValidSolanaAddress(owner)) {
    return c.json({ error: 'Valid ?owner= Solana address is required' }, 400);
  }

  const verified = getAuthenticatedWallet(c.req.header('Authorization'), c.req.url) === owner;
  const [tokens, hasSgt, skrDomain, usdcPrice, plans, ownerAlerts] = await Promise.all([
    getWalletTokens(owner),
    checkHasSgt(owner),
    resolveSkrDomainForAddress(owner),
    getUsdcPrice(),
    verified ? store.getPlansForOwner(owner) : [],
    verified ? store.getAlerts(owner) : [],
  ]);
  const skrBalance = await getSkrBalance(owner, tokens);
  const hasUnlimitedPlans = hasUnlimitedPlanAccess(hasSgt, skrBalance);

  const priority = new Set(plans.filter(p => p.armed).map(p => p.mint));
  const limitedTokens = tokens.sort((a, b) => Number(priority.has(b.mint)) - Number(priority.has(a.mint))).slice(0, 20);
  const overviews = await getTokenOverviewsBatch(limitedTokens.map((t) => t.mint));

  const ownerPlans = new Map(plans.map((plan) => [plan.mint, plan]));
  const recentAlertMints = new Set(
    ownerAlerts.filter((a) => Date.now() - (a.ts || 0) < 6 * 3600_000).map((a) => a.mint),
  );

  const positions = await mapWithConcurrency(limitedTokens, 5, async (tok) => {
    const overview = overviews.get(tok.mint) ?? await getTokenOverview(tok.mint);
    return enrichPosition(tok, {
      store,
      usdcPrice,
      overview,
      plan: ownerPlans.get(tok.mint) || null,
      hasActiveAlert: recentAlertMints.has(tok.mint),
      costHistory: verified ? await store.getCostHistory(owner, tok.mint) : [],
    });
  });

  positions.sort((a, b) => (b.exitCost100Pct || 0) - (a.exitCost100Pct || 0));

  return c.json({
    owner,
    eligibleCount: tokens.length,
    verified,
    hasSgt,
    skrDomain,
    skrBalance,
    hasUnlimitedPlans,
    maxPlansFree: config.maxPlansFree,
    minSkrForPro: config.minSkrForPro,
    fetchedAt: Date.now(),
    positions,
    attribution: 'Data by CoinGecko API',
  });
}

async function loadDemoPositions(store: PlanStore) {
  const [usdcPrice, overviews] = await Promise.all([
    getUsdcPrice(),
    getTokenOverviewsBatch(DEMO_TOKENS.map((t) => t.mint)),
  ]);
  const positions = await mapWithConcurrency(DEMO_TOKENS, 5, async (tok) => {
    const overview = overviews.get(tok.mint) ?? await getTokenOverview(tok.mint);
    return enrichPosition(tok, {
      store,
      usdcPrice,
      overview,
      plan: tok.defaultPlan ? { mint: tok.mint, ...tok.defaultPlan } : null,
      hasActiveAlert: null,
      costHistory: await store.getCostHistory('demo', tok.mint),
    });
  });

  positions.sort((a, b) => (b.exitCost100Pct || 0) - (a.exitCost100Pct || 0));
  const alerts = buildDemoAlerts(positions);
  return {
    owner: 'demo',
    demo: true,
    hasSgt: true,
    skrDomain: 'demo.skr',
    skrBalance: 2_500,
    hasUnlimitedPlans: true,
    maxPlansFree: config.maxPlansFree,
    minSkrForPro: config.minSkrForPro,
    fetchedAt: Date.now(),
    positions,
    alerts,
    attribution: 'Data by CoinGecko API',
  };
}

function refreshDemoInBackground(store: PlanStore) {
  if (demoRefreshInFlight) return demoRefreshInFlight;
  demoRefreshInFlight = loadDemoPositions(store)
    .then((payload) => {
      const now = Date.now();
      demoCache = {
        freshUntil: now + DEMO_FRESH_TTL_MS,
        staleUntil: now + DEMO_STALE_TTL_MS,
        payload,
      };
      return payload;
    })
    .finally(() => {
      demoRefreshInFlight = undefined;
    });
  return demoRefreshInFlight;
}

async function handleDemoPositions(c: Context<ApiEnv>) {
  const now = Date.now();
  if (demoCache && now < demoCache.freshUntil) {
    return c.json(demoCache.payload);
  }
  if (demoCache && now < demoCache.staleUntil) {
    const bg = refreshDemoInBackground(c.env.store).catch(() => {});
    try {
      c.executionCtx.waitUntil(bg);
    } catch {
      // Outside Workers runtime (e.g. unit tests)
    }
    return c.json({ ...demoCache.payload, stale: true });
  }

  const payload = await refreshDemoInBackground(c.env.store);
  return c.json(payload);
}

async function handleTokenDetail(c: Context<ApiEnv, '/token/:mint'>) {
  const mint = c.req.param('mint');
  const owner = c.req.query('owner') || '';
  const isDemo = c.req.query('demo') === '1' && !owner;
  const verified = !!owner && getAuthenticatedWallet(c.req.header('Authorization'), c.req.url) === owner;
  if (!isValidSolanaAddress(mint)) {
    return c.json({ error: 'Invalid token mint address' }, 400);
  }

  const demoToken = isDemo ? findDemoToken(mint) : null;
  const demoRaw = c.req.query('demoRaw');
  if (demoRaw !== undefined && (!demoToken || !/^[1-9][0-9]{0,19}$/.test(demoRaw) ||
      BigInt(demoRaw) > BigInt(demoToken.rawBalance))) {
    return c.json({ error: 'Invalid demo balance' }, 400);
  }
  const store = c.env.store;
  const overviewPromise = getTokenOverview(mint);
  const usdcPromise = getUsdcPrice();
  const originalBalance = demoRaw === undefined || demoRaw === demoToken?.rawBalance;
  const tokenBalancePromise: Promise<Omit<WalletToken, 'mint'> | null> = isValidSolanaAddress(owner)
    ? getWalletTokens(owner).then((tokens) => tokens.find((t) => t.mint === mint) || null)
    : Promise.resolve(
        demoToken
          ? {
              rawBalance: demoRaw ?? demoToken.rawBalance,
              decimals: demoToken.decimals,
              uiAmount: demoRaw ? Number(demoRaw) / 10 ** demoToken.decimals : demoToken.uiAmount,
            }
          : null,
      );

  const [overview, pools, holders, tokenBalance, ladder, historyRows, plan] = await Promise.all([
    overviewPromise,
    getTokenPools(mint),
    getTopHolders(mint),
    tokenBalancePromise,
    Promise.all([overviewPromise, usdcPromise, tokenBalancePromise]).then(([ov, usdc, bal]) =>
      bal
        ? buildExitLadder({
            inputMint: mint,
            rawBalance: bal.rawBalance,
            decimals: bal.decimals,
            coinGeckoPriceUsd: ov.stale ? 0 : ov.priceUsd,
            usdcPriceUsd: usdc,
          })
        : [],
    ),
    verified || (demoToken && originalBalance) ? store.getCostHistory(demoToken ? 'demo' : owner, mint) : Promise.resolve([]),
    verified
      ? store.getPlan(owner, mint)
      : Promise.resolve(demoToken?.defaultPlan ? { mint, ...demoToken.defaultPlan } : null),
  ]);

  const poolAddress = pools.primaryPoolAddress || overview.topPoolAddress;
  const [security, liquidityChange6hPct] = await Promise.all([
    getTokenSecurity(mint, poolAddress),
    getLiquidityChange(store, pools),
  ]);

  const history = historyRows.filter(point => point.ts >= Date.now() - 86400000);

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
    top10HoldersPct: (holders.stale ? null : holders.top10HoldersPct) ?? security.top10FromInfo,
    security: {
      mintAuthorityActive: security.mintAuthorityActive,
      freezeAuthorityActive: security.freezeAuthorityActive,
      isHoneypot: security.isHoneypot,
      gtScore: security.gtScore,
    },
    ladder,
    history,
    exitCostHistory24h: history.map(point => point.costPct),
    plan,
    stale: overview.stale || pools.stale,
    attribution: 'Data by CoinGecko API',
  });
}

portfolioRoutes.get('/positions', handlePositions);
portfolioRoutes.get('/demo/positions', handleDemoPositions);
portfolioRoutes.get('/token/:mint', handleTokenDetail);
