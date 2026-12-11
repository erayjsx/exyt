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

function jupiterHeaders(hasBody = false) {
  const headers: Record<string, string> = {};
  if (hasBody) headers['Content-Type'] = 'application/json';
  if (config.jupiterApiKey) headers['x-api-key'] = config.jupiterApiKey;
  return headers;
}

/**
 * Fetches an unsigned Jupiter Swap v2 order (or quote when taker is omitted).
 */
export async function getJupiterOrder({
  inputMint,
  outputMint = USDC_MINT,
  amount,
  taker,
  fetchImpl = fetch,
}: OrderInput): Promise<JupiterOrder> {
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
      pacing: { key: 'jupiter-order', intervalMs: config.jupiterApiKey ? 1_100 : 2_100 },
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
  return json;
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
    { timeoutMs: 15_000, retries: 1, fetchImpl },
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
