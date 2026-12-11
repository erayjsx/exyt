import { AsyncLocalStorage } from 'node:async_hooks';

/**
 * Resilient fetch helpers shared by CoinGecko, Jupiter and Solana RPC clients.
 * - Per-request timeout (AbortSignal)
 * - Retries with exponential backoff + jitter on network errors, 429 and 5xx
 * - Honors Retry-After on 429
 * - Per-invocation limiter to keep concurrent calls within the Worker's connection budget
 */

const DEFAULT_TIMEOUT_MS = 8_000;
const DEFAULT_RETRIES = 2;

const hostLimits = new Map([
  ['pro-api.coingecko.com', 8],
  ['api.coingecko.com', 4],
  ['api.geckoterminal.com', 3],
  ['api.jup.ag', 6],
]);
const DEFAULT_HOST_LIMIT = 6;

interface FetchContext {
  active: number;
  byHost: Map<string, number>;
  queue: { host: string; resume: () => void }[];
  nextStart: Map<string, number>;
}

const fetchContext = new AsyncLocalStorage<FetchContext>();
const MAX_ACTIVE_FETCHES = 6;

export function withFetchContext<T>(callback: () => T): T {
  return fetchContext.run({ active: 0, byHost: new Map(), queue: [], nextStart: new Map() }, callback);
}

function drain(context: FetchContext) {
  for (let i = 0; i < context.queue.length && context.active < MAX_ACTIVE_FETCHES;) {
    const { host, resume } = context.queue[i];
    const active = context.byHost.get(host) ?? 0;
    if (active >= (hostLimits.get(host) ?? DEFAULT_HOST_LIMIT)) {
      i += 1;
      continue;
    }
    context.queue.splice(i, 1);
    context.byHost.set(host, active + 1);
    context.active += 1;
    resume();
  }
}

async function acquire(context: FetchContext | undefined, host: string) {
  if (!context) return;
  await new Promise<void>((resume) => {
    context.queue.push({ host, resume });
    drain(context);
  });
}

function release(context: FetchContext | undefined, host: string) {
  if (!context) return;
  context.active -= 1;
  context.byHost.set(host, (context.byHost.get(host) ?? 1) - 1);
  drain(context);
}

const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms));

function backoffMs(attempt: number, retryAfterHeader?: string | null) {
  const retryAfter = Number(retryAfterHeader);
  if (Number.isFinite(retryAfter) && retryAfter > 0) {
    return Math.min(retryAfter * 1000, 10_000);
  }
  const base = 400 * 2 ** attempt;
  return base + Math.floor(Math.random() * 250);
}

export class HttpError extends Error {
  readonly status?: number;
  readonly body?: string;

  constructor(message: string, { status, body }: { status?: number; body?: string } = {}) {
    super(message);
    this.name = 'HttpError';
    this.status = status;
    this.body = body;
  }
}

/**
 * fetch() with timeout, retry and per-host concurrency limiting.
 * Returns the final Response (caller decides how to handle non-2xx that are not retried).
 */
export async function resilientFetch(
  url: string,
  init: RequestInit = {},
  { timeoutMs = DEFAULT_TIMEOUT_MS, retries = DEFAULT_RETRIES, fetchImpl = fetch,
    pacing }: { timeoutMs?: number; retries?: number; fetchImpl?: typeof fetch; pacing?: { key: string; intervalMs: number } } = {},
) {
  const context = fetchContext.getStore();
  const host = (() => {
    try {
      return new URL(url).host;
    } catch {
      return 'unknown';
    }
  })();

  let lastError;
  for (let attempt = 0; attempt <= retries; attempt += 1) {
    if (context && pacing) {
      const now = Date.now();
      const start = Math.max(now, context.nextStart.get(pacing.key) ?? now);
      context.nextStart.set(pacing.key, start + pacing.intervalMs);
      if (start > now) await sleep(start - now);
    }
    await acquire(context, host);
    let res;
    try {
      res = await fetchImpl(url, { ...init, signal: AbortSignal.timeout(timeoutMs) });
    } catch (err) {
      lastError = err instanceof Error && err.name === 'TimeoutError'
        ? new Error(`Request to ${host} timed out after ${timeoutMs}ms`)
        : err;
    } finally {
      release(context, host);
    }

    if (res) {
      const retryable = res.status === 429 || res.status >= 500;
      if (!retryable || attempt === retries) return res;
      lastError = new HttpError(`${host} HTTP ${res.status}`, { status: res.status });
      await res.body?.cancel().catch(() => {});
      await sleep(backoffMs(attempt, res.headers.get('retry-after')));
      continue;
    }

    if (attempt < retries) {
      await sleep(backoffMs(attempt));
    }
  }
  throw lastError ?? new Error(`Request to ${host} failed`);
}

/**
 * Runs async mappers with a bounded concurrency, preserving input order.
 */
export async function mapWithConcurrency<T, R>(
  items: readonly T[],
  limit: number,
  mapper: (item: T, index: number) => R | Promise<R>,
): Promise<R[]> {
  const results = new Array<R>(items.length);
  let index = 0;
  const workers = Array.from({ length: Math.max(1, Math.min(limit, items.length)) }, async () => {
    while (index < items.length) {
      const current = index;
      index += 1;
      results[current] = await mapper(items[current], current);
    }
  });
  await Promise.all(workers);
  return results;
}
