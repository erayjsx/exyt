import test from 'node:test';
import assert from 'node:assert/strict';
import { DEMO_TOKENS, buildDemoAlerts, findDemoToken } from '../src/domain/demo.ts';
import { isValidSolanaAddress } from '../src/services/solana.ts';

test('DEMO_TOKENS use valid Solana mainnet mints and exact raw balances', () => {
  assert.ok(DEMO_TOKENS.length >= 4);
  for (const tok of DEMO_TOKENS) {
    assert.equal(isValidSolanaAddress(tok.mint), true, `invalid mint ${tok.mint}`);
    const expected = (BigInt(tok.uiAmount) * 10n ** BigInt(tok.decimals)).toString();
    assert.equal(tok.rawBalance, expected);
    assert.equal(findDemoToken(tok.mint)?.mint, tok.mint);
  }
});

test('buildDemoAlerts surfaces highest exit cost token first', () => {
  const alerts = buildDemoAlerts([
    { mint: 'A', symbol: 'AAA', exitCost100Pct: 2.1, coinGeckoValueUsd: 500, exitProceedsUsd: 490 },
    { mint: 'B', symbol: 'BBB', exitCost100Pct: 11.4, coinGeckoValueUsd: 1000, exitProceedsUsd: 886, plan: { defaultSellPct: 25 } },
  ]);
  assert.equal(alerts.length, 2);
  assert.equal(alerts[0].mint, 'B');
  assert.equal(alerts[0].severity, 'Critical');
  assert.equal(alerts[0].suggestedSellPct, 25);
});
