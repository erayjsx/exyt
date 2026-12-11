import assert from 'node:assert/strict';
import test from 'node:test';
import { getTokenPools } from '../src/services/coingecko.ts';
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
