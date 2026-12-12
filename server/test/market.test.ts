import assert from 'node:assert/strict';
import test from 'node:test';
import { getTokenOverview, getTokenPools, getTopHolders } from '../src/services/coingecko.ts';
import { isValidSolanaAddress } from '../src/services/solana.ts';

test('pool snapshots report real USD reserves independently of price changes', async () => {
  const data = {
    data: [
      { attributes: { address: 'primary', reserve_in_usd: '1200.50', price_change_percentage: { h6: '-80' } } },
      { attributes: { address: 'secondary', reserve_in_usd: '400' } },
      { attributes: { address: 'invalid', reserve_in_usd: 'n/a' } },
    ],
  };
  const pools = await getTokenPools('pool-fixture', async () => Response.json(data));
  assert.equal(pools.primaryPoolAddress, 'primary');
  assert.equal(pools.primaryReserveUsd, 1200.50);
  assert.equal(pools.poolLiquidityUsd, 1600.50);
  assert.equal(Object.hasOwn(pools, 'liquidityChange6hPct'), false);
});

test('Solana address validation checks the decoded key length', () => {
  assert.equal(isValidSolanaAddress('11111111111111111111111111111111'), true);
  assert.equal(isValidSolanaAddress('111111111111111111111111111111111'), false);
  assert.equal(isValidSolanaAddress(' 11111111111111111111111111111111'), false);
});

test('primary pool follows relationship order and never borrows aggregate reserves for history', async () => {
  const overview = await getTokenOverview('ordered', async () => Response.json({
    data: {
      attributes: { total_reserve_in_usd: '5400' },
      relationships: { top_pools: { data: [{ id: 'primary' }, { id: 'other' }] } },
    },
    included: [
      { id: 'other', attributes: { address: 'second', reserve_in_usd: '400' } },
      { id: 'primary', attributes: { address: 'first' } },
    ],
  }));
  assert.equal(overview.topPoolAddress, 'first');
  assert.equal(overview.reserveUsd, 5400);
  assert.equal(overview.primaryReserveUsd, null);
});

test('missing trade counts are distinct from zero trades', async () => {
  const pools = await getTokenPools('trade-counts', async () => Response.json({
    data: [{ attributes: { transactions: { h1: { buys: '0', sells: null } } } }],
  }));
  assert.equal(pools.buys1h, 0);
  assert.equal(pools.sells1h, null);
});

test('holder totals reject missing or invalid shares and keep a reported zero', async () => {
  for (const [id, value, expected] of [
    ['missing', null, null], ['negative', -1, null], ['large', 101, null], ['zero', '0', 0],
  ] as const) {
    const data = [{ percentage: 0 }, { percentage: value }];
    const result = await getTopHolders(id, async () => Response.json({ data }));
    assert.equal(result.top10HoldersPct, expected);
  }
});
