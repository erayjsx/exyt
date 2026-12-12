import type { StoredPlan } from '../storage/plans.ts';

export const COOLDOWN_MS = 60 * 60 * 1000; // 1 hour

export interface RuleMetrics {
  symbol?: string;
  priceUsd?: number | null;
  exitCost100Pct?: number | null;
  liquidityChange6hPct?: number | null;
  buys1h?: number | null;
  sells1h?: number | null;
  top10HoldersPct?: number | null;
}

export interface RuleAlert {
  ruleKey: string;
  severity: 'Critical' | 'Warning' | 'Info';
  symbol: string;
  mint: string;
  title: string;
  detail: string;
  suggestedSellPct: number;
  ts: number;
}

interface RuleInput {
  plan: Pick<StoredPlan,
    'mint' | 'armed' | 'maxExitCostPct' | 'liquidityDropPct' | 'whaleAlertEnabled' |
    'defaultSellPct' | 'entryPriceUsd' | 'takeProfitSteps'>;
  metrics: RuleMetrics;
  nowMs?: number;
  getLastTriggeredMs?: (ruleKey: string) => number;
}

/**
 * Pure rule evaluation for a single armed exit plan.
 * Returns newly triggered alerts respecting the 1-hour per-rule cooldown.
 */
export function evaluateRules({
  plan,
  metrics,
  nowMs = Date.now(),
  getLastTriggeredMs = () => 0,
}: RuleInput): RuleAlert[] {
  if (!plan?.armed) return [];

  const symbol = metrics.symbol || plan.mint.slice(0, 4);
  const triggered: RuleAlert[] = [];

  const canFire = (ruleKey: string) => {
    const last = getLastTriggeredMs(ruleKey) || 0;
    return nowMs - last >= COOLDOWN_MS;
  };

  // 1. Exit cost threshold
  if (
    typeof metrics.exitCost100Pct === 'number' &&
    plan.maxExitCostPct > 0 &&
    metrics.exitCost100Pct >= plan.maxExitCostPct &&
    canFire('exit_cost')
  ) {
    triggered.push({
      ruleKey: 'exit_cost',
      severity: 'Critical',
      symbol,
      mint: plan.mint,
      title: `${symbol} exit cost crossed ${plan.maxExitCostPct}%`,
      detail: `Selling 100% now loses ${metrics.exitCost100Pct.toFixed(1)}% vs CoinGecko spot`,
      suggestedSellPct: plan.defaultSellPct || 25,
      ts: nowMs,
    });
  }

  // 2. Pool liquidity drop (6h)
  if (
    typeof metrics.liquidityChange6hPct === 'number' &&
    plan.liquidityDropPct > 0 &&
    metrics.liquidityChange6hPct <= -plan.liquidityDropPct &&
    canFire('liquidity_drop')
  ) {
    const dropAbs = Math.abs(metrics.liquidityChange6hPct).toFixed(0);
    triggered.push({
      ruleKey: 'liquidity_drop',
      severity: 'Critical',
      symbol,
      mint: plan.mint,
      title: `${symbol} liquidity fell ${dropAbs}% in 6h`,
      detail: [
        metrics.exitCost100Pct != null && Number.isFinite(metrics.exitCost100Pct)
          ? `Exit cost is ${metrics.exitCost100Pct.toFixed(1)}%` : 'Exit quote unavailable',
        metrics.sells1h != null && metrics.buys1h != null
          ? `${metrics.sells1h} sells vs ${metrics.buys1h} buys in 1h` : null,
      ].filter(Boolean).join(' · '),
      suggestedSellPct: plan.defaultSellPct || 25,
      ts: nowMs,
    });
  }

  // 3. Whale concentration alert
  if (
    plan.whaleAlertEnabled &&
    typeof metrics.top10HoldersPct === 'number' &&
    metrics.top10HoldersPct >= 40 &&
    canFire('whale_concentration')
  ) {
    triggered.push({
      ruleKey: 'whale_concentration',
      severity: 'Warning',
      symbol,
      mint: plan.mint,
      title: `${symbol} top 10 holders at ${metrics.top10HoldersPct.toFixed(1)}%`,
      detail: 'High whale concentration detected via CoinGecko onchain holders',
      suggestedSellPct: plan.defaultSellPct || 25,
      ts: nowMs,
    });
  }

  // 4. Take-profit steps
  if (
    Array.isArray(plan.takeProfitSteps) &&
    plan.entryPriceUsd > 0 &&
    typeof metrics.priceUsd === 'number' &&
    metrics.priceUsd > 0
  ) {
    for (const step of plan.takeProfitSteps) {
      if (!step?.enabled || !Number.isFinite(step.multiplier) || step.multiplier <= 1) continue;
      const ruleKey = `tp_${step.multiplier}x`;
      const targetPrice = plan.entryPriceUsd * step.multiplier;
      if (metrics.priceUsd >= targetPrice && canFire(ruleKey)) {
        triggered.push({
          ruleKey,
          severity: 'Info',
          symbol,
          mint: plan.mint,
          title: `${symbol} reached ${step.multiplier}× take-profit`,
          detail: `Spot price hit $${metrics.priceUsd.toPrecision(4)} · Ready to sell ${step.sellPct}%`,
          suggestedSellPct: step.sellPct || plan.defaultSellPct || 25,
          ts: nowMs,
        });
      }
    }
  }

  return triggered;
}
