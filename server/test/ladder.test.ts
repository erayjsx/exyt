import test from 'node:test';
import assert from 'node:assert/strict';
import { buildExitLadder, computeExitCostPct, sliceRawAmount } from '../src/domain/ladder.ts';
import type { JupiterQuote } from '../src/services/jupiter.ts';

test('sliceRawAmount preserves BigInt precision for huge memecoin supplies', () => {
  const raw = '168200000000000'; // 168.2M tokens with 6 decimals
  assert.equal(sliceRawAmount(raw, 10), '16820000000000');
  assert.equal(sliceRawAmount(raw, 25), '42050000000000');
  assert.equal(sliceRawAmount(raw, 50), '84100000000000');
  assert.equal(sliceRawAmount(raw, 100), '168200000000000');
});

test('computeExitCostPct calculates slippage loss vs CoinGecko reference', () => {
  assert.equal(computeExitCostPct(1270.88, 1113.29), 12.4);
  assert.equal(computeExitCostPct(100, 102), 0); // positive price improvement clamps to 0
  assert.equal(computeExitCostPct(0, 0), 0);
});

test('buildExitLadder computes 10/25/50/100 slices from Jupiter quotes', async () => {
  const mockOrders: Record<string, JupiterQuote> = {
    '10000000': { outAmount: '98000000' },  // $98 vs $100 ref -> 2.0%
    '25000000': { outAmount: '238000000' }, // $238 vs $250 ref -> 4.8%
    '50000000': { outAmount: '460000000' }, // $460 vs $500 ref -> 8.0%
    '100000000': { outAmount: '876000000' }, // $876 vs $1000 ref -> 12.4%
  };

  const ladder = await buildExitLadder({
    inputMint: '7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU',
    rawBalance: '100000000', // 100 tokens @ 6 decimals
    decimals: 6,
    coinGeckoPriceUsd: 10.0,
    usdcPriceUsd: 1.0,
    getOrderFn: async ({ amount }) => mockOrders[amount],
  });

  assert.equal(ladder.length, 4);
  assert.deepEqual(
    ladder.map((s) => ({ pct: s.pct, cost: s.exitCostPct, usd: s.proceedsUsd })),
    [
      { pct: 10, cost: 2.0, usd: 98 },
      { pct: 25, cost: 4.8, usd: 238 },
      { pct: 50, cost: 8.0, usd: 460 },
      { pct: 100, cost: 12.4, usd: 876 },
    ],
  );
});

test('no route is not a zero-cost sale and USD is distinct from USDC', async () => {
  const input = { inputMint: 'm', decimals: 0, rawBalance: '100', coinGeckoPriceUsd: 1, slices: [100] };
  for (const getOrderFn of [async () => ({ outAmount: '0' }), async () => { throw Error('timeout'); }]) {
    const [quote] = await buildExitLadder({ ...input, getOrderFn });
    assert.equal(quote.quoteAvailable, false);
    assert.equal(quote.exitCostPct, null);
  }
  const [quote] = await buildExitLadder({ ...input, usdcPriceUsd: 0.98, getOrderFn: async () => ({ outAmount: '90000000' }) });
  assert.equal(quote.proceedsUsdc, 90);
  assert.equal(quote.proceedsUsd, 88.2);
});

test('nonfinite USDC rates cannot produce an available quote', async () => {
  for (const rate of [NaN, Infinity]) {
    let calls = 0;
    const [quote] = await buildExitLadder({
      inputMint: 'm', rawBalance: '100', decimals: 0, coinGeckoPriceUsd: 1,
      usdcPriceUsd: rate, slices: [100],
      getOrderFn: async () => { calls++; return { outAmount: '1000000' }; },
    });
    assert.equal(calls, 0);
    assert.equal(quote.quoteAvailable, false);
    assert.equal(quote.exitCostPct, null);
  }
});
