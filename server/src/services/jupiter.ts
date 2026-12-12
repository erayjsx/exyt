import { USDC_MINT, config } from '../config.ts';
import { resilientFetch } from '../lib/http.ts';

export interface OrderInput {
  inputMint: string;
  outputMint?: string;
  amount: string;
  taker?: string;
  fetchImpl?: typeof fetch;
}

export interface JupiterQuote {
  outAmount?: string;
  outputAmount?: string;
}

type JupiterResponse = Record<string, unknown> & { error?: string; message?: string };
type JupiterOrder = JupiterQuote & JupiterResponse;

interface ExecutionInput {
  requestId: string;
  signedTransaction: string;
  lastValidBlockHeight?: string;
  fetchImpl?: typeof fetch;
}

const QUOTE_CACHE_TTL_MS = 20_000;
const MAX_QUOTE_CACHE = 256;
const quoteCache = new Map<string, { data: JupiterOrder; expiresAt: number }>();
const quoteInFlight = new Map<string, Promise<JupiterOrder>>();

function jupiterHeaders(hasBody = false) {
  const headers: Record<string, string> = {};
  if (hasBody) headers['Content-Type'] = 'application/json';
  if (config.jupiterApiKey) headers['x-api-key'] = config.jupiterApiKey;
  return headers;
}

/**
 * Fetches an unsigned Jupiter Swap v2 order (or quote when taker is omitted).
 * Read-only quotes (!taker) are deduplicated and cached briefly (20s) to keep
 * portfolio & token detail screens snappy. Live swap orders (with taker) are
 * never cached so every signed transaction is fresh.
 */
export async function getJupiterOrder({
  inputMint,
  outputMint = USDC_MINT,
  amount,
  taker,
  fetchImpl = fetch,
}: OrderInput): Promise<JupiterOrder> {
  const useCache = !taker && fetchImpl === fetch;
  const cacheKey = useCache ? `${inputMint}:${outputMint}:${amount}` : '';
  if (useCache) {
    const cached = quoteCache.get(cacheKey);
    if (cached && Date.now() < cached.expiresAt) return cached.data;
    const inflight = quoteInFlight.get(cacheKey);
    if (inflight) return inflight;
  }

  const run = async (): Promise<JupiterOrder> => {
    const qs = new URLSearchParams({
      inputMint,
      outputMint,
      amount: String(amount),
      maxSupportedTransactionVersion: '0',
      excludeRouters: 'jupiterz',
    });
    if (taker) qs.set('taker', taker);

    const url = `${config.jupiterBaseUrl}/order?${qs.toString()}`;
    const res = await resilientFetch(
      url,
      {
        method: 'GET',
        headers: jupiterHeaders(false),
      },
      {
        timeoutMs: 9_000,
        retries: 2,
        fetchImpl,
        pacing: { key: 'jupiter-order', intervalMs: config.jupiterApiKey ? 120 : 500 },
      },
    );
    const text = await res.text();
    let json: JupiterOrder;
    try {
      json = JSON.parse(text);
    } catch {
      throw new Error(`Jupiter /order returned non-JSON (${res.status}): ${text.slice(0, 200)}`);
    }
    if (!res.ok) {
      throw new Error(json?.error || json?.message || `Jupiter /order failed (${res.status})`);
    }
    if (useCache) {
      quoteCache.delete(cacheKey);
      quoteCache.set(cacheKey, { data: json, expiresAt: Date.now() + QUOTE_CACHE_TTL_MS });
      const oldest = quoteCache.keys().next().value;
      if (quoteCache.size > MAX_QUOTE_CACHE && oldest !== undefined) quoteCache.delete(oldest);
    }
    return json;
  };

  if (!useCache) return run();
  const promise = run().finally(() => quoteInFlight.delete(cacheKey));
  quoteInFlight.set(cacheKey, promise);
  return promise;
}

/**
 * Submits a base64 signed transaction + requestId to Jupiter Swap v2 /execute.
 * Always inspect `state` in the returned payload (`confirmed` / `accepted` / `rejected` / `failed`).
 */
export async function executeJupiterOrder({
  requestId,
  signedTransaction,
  lastValidBlockHeight,
  fetchImpl = fetch,
}: ExecutionInput): Promise<Record<string, unknown>> {
  const url = `${config.jupiterBaseUrl}/execute`;
  const res = await resilientFetch(
    url,
    {
      method: 'POST',
      headers: jupiterHeaders(true),
      body: JSON.stringify({ requestId, signedTransaction, lastValidBlockHeight }),
    },
    // The provider may already have accepted the signed submission on timeout.
    { timeoutMs: 15_000, retries: 0, fetchImpl },
  );
  const text = await res.text();
  let json: JupiterResponse;
  try {
    json = JSON.parse(text);
  } catch {
    throw new Error(`Jupiter /execute returned non-JSON (${res.status}): ${text.slice(0, 200)}`);
  }
  if (!res.ok) {
    throw new Error(json?.error || json?.message || `Jupiter /execute failed (${res.status})`);
  }
  return json;
}
