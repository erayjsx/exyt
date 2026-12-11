import { config } from '../config.ts';
import { resilientFetch } from '../lib/http.ts';

type NumericValue = string | number | null;
type Resource<Attributes> = { attributes?: Attributes };

interface PoolAttributes {
  address?: string;
  reserve_in_usd?: NumericValue;
  transactions?: { h1?: { buys?: NumericValue; sells?: NumericValue } };
}

interface TokenOverviewAttributes {
  symbol?: string;
  name?: string;
  image_url?: string;
  price_usd?: NumericValue;
  total_reserve_in_usd?: NumericValue;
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
const MAX_CACHE_ENTRIES = 512;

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
  const fallback = entry && now - entry.fetchedAt < ttlMs * 5 ? entry.data as T : null;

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
    cache.delete(cacheKey);
    cache.set(cacheKey, { data: json, fetchedAt: Date.now() });
    const oldest = cache.keys().next().value;
    if (cache.size > MAX_CACHE_ENTRIES && oldest !== undefined) cache.delete(oldest);
    return { data: json, stale: false };
  } catch (err) {
    return { data: fallback, stale: true, error: err instanceof Error ? err.message : String(err) };
  }
}

function sanitizeImageUrl(raw: unknown) {
  if (typeof raw !== 'string') return null;
  const trimmed = raw.trim();
  if (!trimmed.startsWith('http://') && !trimmed.startsWith('https://')) return null;
  if (trimmed.endsWith('/missing.png') || trimmed.includes('missing.png')) return null;
  return trimmed;
}

export async function getTokenOverview(mint: string, fetchImpl = fetch) {
  const res = await cachedFetchJson<{
    data?: Resource<TokenOverviewAttributes>;
    included?: Resource<PoolAttributes>[];
  }>(
    `token:${mint}`,
    60_000,
    () => buildOnchainRequest(`/networks/solana/tokens/${mint}?include=top_pools`),
    fetchImpl,
  );
  const attrs = res.data?.data?.attributes;
  const includedPools = Array.isArray(res.data?.included) ? res.data.included : [];
  const topPool = includedPools[0];
  return {
    stale: res.stale,
    symbol: attrs?.symbol || null,
    name: attrs?.name || null,
    imageUrl: sanitizeImageUrl(attrs?.image_url),
    priceUsd: Number(attrs?.price_usd || 0),
    topPoolAddress: topPool?.attributes?.address || null,
    reserveUsd: Number(topPool?.attributes?.reserve_in_usd || attrs?.total_reserve_in_usd || 0),
  };
}

function poolReserve(value?: NumericValue) {
  if (value == null || value === '') return null;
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
    (sum, p) => sum + (poolReserve(p?.attributes?.reserve_in_usd) ?? 0),
    0,
  );
  const tx1h = primary?.transactions?.h1 || {};
  return {
    stale: res.stale,
    primaryPoolAddress: primary?.address || null,
    primaryReserveUsd: poolReserve(primary?.reserve_in_usd),
    poolLiquidityUsd: totalLiquidityUsd,
    buys1h: Number(tx1h.buys || 0),
    sells1h: Number(tx1h.sells || 0),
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
  const top10Pct = holders
    .slice(0, 10)
    .reduce((sum, h) => sum + Number(h?.percentage ?? h?.attributes?.percentage ?? 0), 0);
  return {
    stale: res.stale,
    top10HoldersPct: Math.round(top10Pct * 10) / 10,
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
  const tokenInfo =
    items.find((item) => item?.attributes?.address?.toLowerCase() === mint.toLowerCase()) ||
    items[0];
  const attrs = tokenInfo?.attributes || {};
  const mintAuthorityActive = String(attrs.mint_authority || '').toLowerCase() === 'yes';
  const freezeAuthorityActive = String(attrs.freeze_authority || '').toLowerCase() === 'yes';
  const isHoneypot = String(attrs.is_honeypot || '').toLowerCase() === 'true';
  const gtScore = Number(attrs.gt_score || 0);
  const top10FromInfo = Number(attrs?.holders?.distribution_percentage?.top_10 || 0) || null;
  return {
    stale: res.stale,
    mintAuthorityActive,
    freezeAuthorityActive,
    isHoneypot,
    gtScore: Math.round(gtScore),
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
  return Number(res.data?.['usd-coin']?.usd || 1.0);
}
