import test from 'node:test';
import assert from 'node:assert/strict';
import { COOLDOWN_MS, evaluateRules } from '../src/domain/rules.ts';

const basePlan = {
  mint: '7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU',
  armed: true,
  maxExitCostPct: 10,
  liquidityDropPct: 25,
  whaleAlertEnabled: true,
  defaultSellPct: 25,
  entryPriceUsd: 0.005,
  takeProfitSteps: [
    { multiplier: 2, sellPct: 25, enabled: true },
    { multiplier: 3, sellPct: 50, enabled: false },
  ],
};

test('evaluateRules triggers exit cost, liquidity drop, whale, and take-profit alerts', () => {
  const alerts = evaluateRules({
    plan: basePlan,
    metrics: {
      symbol: 'SAMO',
      priceUsd: 0.011, // > 2x of 0.005
      exitCost100Pct: 12.4,
      liquidityChange6hPct: -31,
      buys1h: 19,
      sells1h: 68,
      top10HoldersPct: 43.8,
    },
    nowMs: 1_000_000_000,
  });

  assert.deepEqual(
    alerts.map((a) => a.ruleKey),
    ['exit_cost', 'liquidity_drop', 'whale_concentration', 'tp_2x'],
  );
});

test('evaluateRules enforces 1-hour cooldown per rule', () => {
  const now = 2_000_000_000;
  const alerts = evaluateRules({
    plan: basePlan,
    metrics: {
      symbol: 'SAMO',
      priceUsd: 0.006,
      exitCost100Pct: 12.4,
      liquidityChange6hPct: -31,
      top10HoldersPct: 20,
    },
    nowMs: now,
    getLastTriggeredMs: (ruleKey) => (ruleKey === 'exit_cost' ? now - COOLDOWN_MS + 1000 : 0),
  });

  assert.deepEqual(
    alerts.map((a) => a.ruleKey),
    ['liquidity_drop'],
  );
});

test('evaluateRules returns nothing when plan is paused', () => {
  const alerts = evaluateRules({
    plan: { ...basePlan, armed: false },
    metrics: { symbol: 'SAMO', exitCost100Pct: 50, liquidityChange6hPct: -90 },
  });
  assert.equal(alerts.length, 0);
});

test('liquidity alerts distinguish unavailable quotes from measured zeroes', () => {
  const metrics = { liquidityChange6hPct: -30, exitCost100Pct: null };
  const [unknown] = evaluateRules({ plan: basePlan, metrics });
  assert.equal(unknown.detail, 'Exit quote unavailable');
  const [zero] = evaluateRules({
    plan: basePlan,
    metrics: { ...metrics, exitCost100Pct: 0, buys1h: 0, sells1h: 0 },
  });
  assert.equal(zero.detail, 'Exit cost is 0.0% · 0 sells vs 0 buys in 1h');
});
