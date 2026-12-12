import { USDC_MINT } from '../config.ts';
import { getJupiterOrder, type JupiterQuote, type OrderInput } from '../services/jupiter.ts';

export const DEFAULT_SLICES = [10, 25, 50, 100];
const USDC_DECIMALS = 6;

interface LadderInput {
  inputMint: string;
  rawBalance: string | bigint;
  decimals: number;
  coinGeckoPriceUsd: number;
  usdcPriceUsd?: number;
  taker?: string;
  slices?: number[];
  getOrderFn?: (input: OrderInput) => Promise<JupiterQuote>;
}

/**
 * Computes raw token amount for a percentage slice using BigInt (lossless for large supplies).
 */
export function sliceRawAmount(rawBalance: string | bigint, pct: number) {
  const total = BigInt(rawBalance);
  if (total <= 0n) return '0';
  const clamped = BigInt(Math.max(1, Math.min(100, Math.round(pct))));
  return ((total * clamped) / 100n).toString();
}

/**
 * Converts a raw token amount string + decimals to a JS number for display/valuation.
 */
export function rawToUiAmount(rawAmount: string | bigint, decimals: number) {
  const raw = BigInt(rawAmount);
  if (raw === 0n) return 0;
  const factor = 10 ** decimals;
  return Number(raw) / factor;
}

/**
 * Computes real exit cost percentage compared to CoinGecko reference value.
 * Positive number means loss vs spot (e.g. 12.4 means -12.4% exit cost).
 */
export function computeExitCostPct(referenceUsd: number, proceedsUsd: number) {
  if (!Number.isFinite(referenceUsd) || referenceUsd <= 0) return 0;
  if (!Number.isFinite(proceedsUsd) || proceedsUsd <= 0) return 100;
  const raw = ((referenceUsd - proceedsUsd) / referenceUsd) * 100;
  return Math.max(0, Math.round(raw * 10) / 10);
}

/**
 * Fetches Jupiter quotes for the requested slices (default 10/25/50/100%).
 * For watcher ticks or positions list, pass slices: [100] to save 75% quote calls.
 */
export async function buildExitLadder({
  inputMint,
  rawBalance,
  decimals,
  coinGeckoPriceUsd,
  usdcPriceUsd = 1.0,
  taker,
  slices = DEFAULT_SLICES,
  getOrderFn = getJupiterOrder,
}: LadderInput) {
  const results = await Promise.all(
    slices.map(async (pct) => {
      const amount = sliceRawAmount(rawBalance, pct);
      const refUsd = rawToUiAmount(amount, decimals) * coinGeckoPriceUsd;
      if (amount === '0' || !Number.isFinite(refUsd) || refUsd <= 0 || !Number.isFinite(usdcPriceUsd) || usdcPriceUsd <= 0) {
        return { pct, rawAmount: amount, proceedsUsd: 0, referenceUsd: round2(refUsd), exitCostPct: null, quoteAvailable: false };
      }
      try {
        const order = await getOrderFn({
          inputMint,
          outputMint: USDC_MINT,
          amount,
          taker,
        });
        const outRaw = order?.outAmount ?? order?.outputAmount ?? '0';
        const outUsdc = rawToUiAmount(outRaw, USDC_DECIMALS);
        if (!Number.isFinite(outUsdc) || outUsdc <= 0) throw new Error('No sell route');
        const proceedsUsd = outUsdc * usdcPriceUsd;
        if (!Number.isFinite(proceedsUsd)) throw new Error('Invalid USD estimate');
        const exitCostPct = computeExitCostPct(refUsd, proceedsUsd);
        return {
          pct,
          rawAmount: amount,
          proceedsUsd: round2(proceedsUsd),
          proceedsUsdc: outUsdc,
          referenceUsd: round2(refUsd),
          exitCostPct,
          quoteAvailable: outUsdc > 0,
        };
      } catch (err) {
        return {
          pct,
          rawAmount: amount,
          proceedsUsd: 0,
          referenceUsd: round2(refUsd),
          exitCostPct: null,
          quoteAvailable: false,
          error: err instanceof Error ? err.message : String(err),
        };
      }
    }),
  );
  return results;
}

function round2(n: number) {
  return Math.round(n * 100) / 100;
}
