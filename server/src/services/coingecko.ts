import { config } from '../config.ts';
import { resilientFetch } from '../lib/http.ts';

type NumericValue = string | number | null;
type Resource<Attributes> = {
  id?: string;
  attributes?: Attributes;
  relationships?: { top_pools?: { data?: { id?: string }[] } };
};

interface PoolAttributes {
  address?: string;
  reserve_in_usd?: NumericValue;
  transactions?: { h1?: { buys?: NumericValue; sells?: NumericValue } };
}

interface TokenOverviewAttributes {
  address?: string;
  symbol?: string;
  name?: string;
  image_url?: string;
  price_usd?: NumericValue;
  total_reserve_in_usd?: NumericValue;
}

export interface TokenOverviewResult {
  stale: boolean;
  symbol: string | null;
  name: string | null;
  imageUrl: string | null;
  priceUsd: number;
  topPoolAddress: string | null;
  reserveUsd: number;
  primaryReserveUsd: number | null;
  buys1h: number | null;
  sells1h: number | null;
}

interface Holder {
  percentage?: NumericValue;
  attributes?: { percentage?: NumericValue };
}

interface TokenSecurityAttributes {
  address?: string;
  mint_authority?: string;
  freeze_authority?: string;
  is_honeypot?: string | boolean;
  gt_score?: NumericValue;
  holders?: { distribution_percentage?: { top_10?: NumericValue } };
}

interface MarketResponse<T> {
  data: T | null;
  stale: boolean;
  planRestricted?: boolean;
  error?: string;
}

const cache = new Map<string, { data: unknown; fetchedAt: number }>();
const inFlight = new Map<string, Promise<MarketResponse<unknown>>>();
const MAX_CACHE_ENTRIES = 512;

function setCacheEntry(cacheKey: string, data: unknown) {
  cache.delete(cacheKey);
  cache.set(cacheKey, { data, fetchedAt: Date.now() });
  const oldest = cache.keys().next().value;
  if (cache.size > MAX_CACHE_ENTRIES && oldest !== undefined) cache.delete(oldest);
}

function buildOnchainRequest(subpath: string): { url: string; headers: HeadersInit } {
  if (config.coingeckoPlan === 'pro' && config.coingeckoApiKey) {
    return {
      url: `https://pro-api.coingecko.com/api/v3/onchain${subpath}`,
      headers: { 'x-cg-pro-api-key': config.coingeckoApiKey },
    };
  }
  if (config.coingeckoPlan === 'demo' && config.coingeckoApiKey) {
    return {
      url: `https://api.coingecko.com/api/v3/onchain${subpath}`,
      headers: { 'x-cg-demo-api-key': config.coingeckoApiKey },
    };
  }
  // Keyless fallback uses public GeckoTerminal API v2
  return {
    url: `https://api.geckoterminal.com/api/v2${subpath}`,
    headers: {},
  };
}

async function cachedFetchJson<T>(
  cacheKey: string,
  ttlMs: number,
  requestBuilder: () => { url: string; headers: HeadersInit },
  fetchImpl = fetch,
): Promise<MarketResponse<T>> {
  const now = Date.now();
  const entry = cache.get(cacheKey);
  if (entry && now - entry.fetchedAt < ttlMs) {
    return { data: entry.data as T, stale: false };
  }
  const existingInFlight = fetchImpl === fetch ? inFlight.get(cacheKey) : undefined;
  if (existingInFlight) return existingInFlight as Promise<MarketResponse<T>>;

  const fallback = entry && now - entry.fetchedAt < ttlMs * 5 ? entry.data as T : null;

  const task = (async (): Promise<MarketResponse<T>> => {
    const { url, headers } = requestBuilder();
    try {
      const res = await resilientFetch(url, { headers }, { timeoutMs: 8_000, retries: 2, fetchImpl });
      if (res.status === 401 || res.status === 403) {
        return { data: fallback, stale: true, planRestricted: true };
      }
      if (!res.ok) {
        throw new Error(`CoinGecko HTTP ${res.status}`);
      }
      const json = await res.json<T>();
      setCacheEntry(cacheKey, json);
      return { data: json, stale: false };
    } catch (err) {
      return { data: fallback, stale: true, error: err instanceof Error ? err.message : String(err) };
    }
  })();

  if (fetchImpl !== fetch) return task;
  const tracked = task.finally(() => inFlight.delete(cacheKey));
  inFlight.set(cacheKey, tracked as Promise<MarketResponse<unknown>>);
  return tracked;
}

function sanitizeImageUrl(raw: unknown) {
  if (typeof raw !== 'string') return null;
  const trimmed = raw.trim();
  if (!trimmed.startsWith('http://') && !trimmed.startsWith('https://')) return null;
  if (trimmed.endsWith('/missing.png') || trimmed.includes('missing.png')) return null;
  return trimmed;
}

function tradeCount(value?: NumericValue) {
  const count = nonNegativeNumber(value);
  return count !== null && Number.isSafeInteger(count) ? count : null;
}

function parseOverviewResource(
  token: Resource<TokenOverviewAttributes> | undefined,
  includedPools: Resource<PoolAttributes>[],
  stale: boolean,
): TokenOverviewResult {
  const attrs = token?.attributes;
  const firstId = token?.relationships?.top_pools?.data?.[0]?.id;
  const topPool = firstId ? includedPools.find(pool => pool.id === firstId) : includedPools[0];
  const primaryReserveUsd = nonNegativeNumber(topPool?.attributes?.reserve_in_usd);
  const tx1h = topPool?.attributes?.transactions?.h1 || {};
  return {
    stale,
    symbol: attrs?.symbol || null,
    name: attrs?.name || null,
    imageUrl: sanitizeImageUrl(attrs?.image_url),
    priceUsd: Number(attrs?.price_usd || 0),
    topPoolAddress: topPool?.attributes?.address || null,
    primaryReserveUsd,
    reserveUsd: primaryReserveUsd ?? nonNegativeNumber(attrs?.total_reserve_in_usd) ?? 0,
    buys1h: tradeCount(tx1h.buys),
    sells1h: tradeCount(tx1h.sells),
  };
}

export async function getTokenOverview(mint: string, fetchImpl = fetch): Promise<TokenOverviewResult> {
  const res = await cachedFetchJson<{
    data?: Resource<TokenOverviewAttributes>;
    included?: Resource<PoolAttributes>[];
  }>(
    `token:${mint}`,
    60_000,
    () => buildOnchainRequest(`/networks/solana/tokens/${mint}?include=top_pools`),
    fetchImpl,
  );
  const includedPools = Array.isArray(res.data?.included) ? res.data.included : [];
  return parseOverviewResource(res.data?.data, includedPools, res.stale);
}

/**
 * Fetches CoinGecko onchain token overviews + top pools for up to 30 mints in a
 * single HTTP request and warms the per-token cache for instant detail views.
 */
export async function getTokenOverviewsBatch(
  mints: readonly string[],
  fetchImpl = fetch,
): Promise<Map<string, TokenOverviewResult>> {
  const results = new Map<string, TokenOverviewResult>();
  const missing: string[] = [];
  const now = Date.now();

  for (const mint of mints) {
    const cached = cache.get(`token:${mint}`);
    if (cached && now - cached.fetchedAt < 60_000) {
      const payload = cached.data as {
        data?: Resource<TokenOverviewAttributes>;
        included?: Resource<PoolAttributes>[];
      };
      results.set(
        mint,
        parseOverviewResource(payload?.data, Array.isArray(payload?.included) ? payload.included : [], false),
      );
    } else if (!missing.includes(mint)) {
      missing.push(mint);
    }
  }

  for (let i = 0; i < missing.length; i += 30) {
    const chunk = missing.slice(i, i + 30);
    const { url, headers } = buildOnchainRequest(
      `/networks/solana/tokens/multi/${chunk.join(',')}?include=top_pools`,
    );
    try {
      const res = await resilientFetch(url, { headers }, { timeoutMs: 8_000, retries: 1, fetchImpl });
      if (!res.ok) throw new Error(`CoinGecko batch HTTP ${res.status}`);
      const json = await res.json<{
        data?: Resource<TokenOverviewAttributes>[];
        included?: Resource<PoolAttributes>[];
      }>();
      const includedById = new Map<string, Resource<PoolAttributes>>();
      for (const pool of Array.isArray(json.included) ? json.included : []) {
        if (pool?.id) includedById.set(pool.id, pool);
      }
      for (const item of Array.isArray(json.data) ? json.data : []) {
        const mint = item?.attributes?.address;
        if (!mint) continue;
        const poolIds = item?.relationships?.top_pools?.data?.map((p) => p?.id).filter(Boolean) as string[] | undefined;
        const matchedPools = (poolIds ?? [])
          .map((id) => includedById.get(id))
          .filter((p): p is Resource<PoolAttributes> => Boolean(p));
        setCacheEntry(`token:${mint}`, { data: item, included: matchedPools });
        results.set(mint, parseOverviewResource(item, matchedPools, false));
      }
    } catch {
      // Fall back per-token below for any mints not filled by batch
    }
  }

  const stillMissing = mints.filter((m) => !results.has(m));
  if (stillMissing.length > 0) {
    const fallbacks = await Promise.all(stillMissing.map(async (m) => [m, await getTokenOverview(m, fetchImpl)] as const));
    for (const [m, ov] of fallbacks) results.set(m, ov);
  }
  return results;
}

function nonNegativeNumber(value?: NumericValue) {
  if (value == null || (typeof value === 'string' && !value.trim())) return null;
  const reserve = Number(value);
  return Number.isFinite(reserve) && reserve >= 0 ? reserve : null;
}

export async function getTokenPools(mint: string, fetchImpl = fetch) {
  const res = await cachedFetchJson<{ data?: Resource<PoolAttributes>[] }>(
    `pools:${mint}`,
    60_000,
    () => buildOnchainRequest(`/networks/solana/tokens/${mint}/pools`),
    fetchImpl,
  );
  const pools = Array.isArray(res.data?.data) ? res.data.data : [];
  const primary = pools[0]?.attributes;
  const totalLiquidityUsd = pools.reduce(
    (sum, p) => sum + (nonNegativeNumber(p?.attributes?.reserve_in_usd) ?? 0),
    0,
  );
  const tx1h = primary?.transactions?.h1 || {};
  return {
    stale: res.stale,
    primaryPoolAddress: primary?.address || null,
    primaryReserveUsd: nonNegativeNumber(primary?.reserve_in_usd),
    poolLiquidityUsd: totalLiquidityUsd,
    buys1h: tradeCount(tx1h.buys),
    sells1h: tradeCount(tx1h.sells),
  };
}

export async function getTopHolders(mint: string, fetchImpl = fetch) {
  const res = await cachedFetchJson<{ data?: Resource<{ holders?: Holder[] }> | Holder[] }>(
    `holders:${mint}`,
    120_000,
    () => buildOnchainRequest(`/networks/solana/tokens/${mint}/top_holders?holders=10`),
    fetchImpl,
  );
  const resource = res.data?.data;
  const holders = Array.isArray(resource) ? resource
    : Array.isArray(resource?.attributes?.holders) ? resource.attributes.holders
    : [];
  if (holders.length === 0) {
    return { stale: res.stale, top10HoldersPct: null, planRestricted: Boolean(res.planRestricted) };
  }
  let top10Pct = 0;
  for (const holder of holders.slice(0, 10)) {
    const share = nonNegativeNumber(holder?.percentage ?? holder?.attributes?.percentage);
    if (share === null || share > 100) {
      return { stale: res.stale, top10HoldersPct: null, planRestricted: false };
    }
    top10Pct += share;
  }
  return {
    stale: res.stale,
    top10HoldersPct: top10Pct > 100.05 ? null : Math.round(top10Pct * 10) / 10,
    planRestricted: false,
  };
}

export async function getTokenSecurity(mint: string, poolAddress: string | null, fetchImpl = fetch) {
  const subpath = poolAddress
    ? `/networks/solana/pools/${poolAddress}/info`
    : `/networks/solana/tokens/${mint}/info`;
  const res = await cachedFetchJson<{
    data?: Resource<TokenSecurityAttributes> | Resource<TokenSecurityAttributes>[];
  }>(
    `security:${mint}`,
    30 * 60_000, // 30 minutes
    () => buildOnchainRequest(subpath),
    fetchImpl,
  );
  const items = Array.isArray(res.data?.data) ? res.data.data : [res.data?.data].filter(Boolean);
  const attrs = res.stale ? undefined : items.find(item => item?.attributes?.address === mint)?.attributes;
  const flag = (value: unknown) => {
    switch (String(value).toLowerCase()) {
      case 'yes': case 'true': return true;
      case 'no': case 'false': return false;
      default: return null;
    }
  };
  const mintAuthorityActive = flag(attrs?.mint_authority);
  const freezeAuthorityActive = flag(attrs?.freeze_authority);
  const isHoneypot = flag(attrs?.is_honeypot);
  const gtScore = nonNegativeNumber(attrs?.gt_score);
  const share = nonNegativeNumber(attrs?.holders?.distribution_percentage?.top_10);
  const top10FromInfo = share !== null && share <= 100 ? share : null;
  return {
    stale: res.stale,
    mintAuthorityActive,
    freezeAuthorityActive,
    isHoneypot,
    gtScore: gtScore === null ? null : Math.round(gtScore),
    top10FromInfo,
  };
}

export async function getUsdcPrice(fetchImpl = fetch) {
  const res = await cachedFetchJson<{ 'usd-coin'?: { usd?: NumericValue } }>(
    'usdc:price',
    5 * 60_000,
    () => {
      if (config.coingeckoPlan === 'pro' && config.coingeckoApiKey) {
        return {
          url: 'https://pro-api.coingecko.com/api/v3/simple/price?ids=usd-coin&vs_currencies=usd',
          headers: { 'x-cg-pro-api-key': config.coingeckoApiKey },
        };
      }
      const headers: HeadersInit =
        config.coingeckoPlan === 'demo' && config.coingeckoApiKey
          ? { 'x-cg-demo-api-key': config.coingeckoApiKey }
          : {};
      return {
        url: 'https://api.coingecko.com/api/v3/simple/price?ids=usd-coin&vs_currencies=usd',
        headers,
      };
    },
    fetchImpl,
  );
  const price = Number(res.data?.['usd-coin']?.usd);
  return !res.stale && Number.isFinite(price) && price > 0 ? price : 0;
}
