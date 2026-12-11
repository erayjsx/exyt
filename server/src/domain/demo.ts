/**
 * Curated Solana Mainnet memecoin holdings for Demo Mode.
 * Uses real Mainnet mints with fixed simulated balances so Demo Mode always
 * displays live CoinGecko prices, GeckoTerminal pools/security, and real DEX
 * exit ladders without relying on a third-party wallet.
 */

function toRawAmount(uiAmount: number, decimals: number) {
  return (BigInt(Math.round(uiAmount)) * 10n ** BigInt(decimals)).toString();
}

export const DEMO_TOKENS = [
  {
    mint: '7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU',
    fallbackSymbol: 'SAMO',
    fallbackName: 'Samoyedcoin',
    fallbackImageUrl: 'https://coin-images.coingecko.com/coins/images/15051/large/IXeEj5e.png?1696514710',
    decimals: 9,
    uiAmount: 38_000_000,
    rawBalance: toRawAmount(38_000_000, 9),
    defaultPlan: {
      armed: true,
      maxExitCostPct: 10,
      liquidityDrop6hPct: 25,
      whaleAlert: true,
      defaultSellPct: 25,
      takeProfitSteps: [
        { multiple: 2, sellPct: 25 },
        { multiple: 4, sellPct: 25 },
      ],
      triggerMode: 'AlertAndSell',
    },
  },
  {
    mint: 'DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263',
    fallbackSymbol: 'BONK',
    fallbackName: 'Bonk',
    fallbackImageUrl: 'https://coin-images.coingecko.com/coins/images/28600/large/bonk.jpg?1696527587',
    decimals: 5,
    uiAmount: 1_200_000_000,
    rawBalance: toRawAmount(1_200_000_000, 5),
    defaultPlan: {
      armed: true,
      maxExitCostPct: 8,
      liquidityDrop6hPct: 25,
      whaleAlert: true,
      defaultSellPct: 25,
      takeProfitSteps: [{ multiple: 2, sellPct: 25 }],
      triggerMode: 'AlertAndSell',
    },
  },
  {
    mint: 'EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm',
    fallbackSymbol: 'WIF',
    fallbackName: 'dogwifhat',
    fallbackImageUrl: 'https://coin-images.coingecko.com/coins/images/33566/large/dogwifhat.jpg?1702499428',
    decimals: 6,
    uiAmount: 15_000,
    rawBalance: toRawAmount(15_000, 6),
    defaultPlan: {
      armed: true,
      maxExitCostPct: 6,
      liquidityDrop6hPct: 20,
      whaleAlert: true,
      defaultSellPct: 25,
      takeProfitSteps: [{ multiple: 2, sellPct: 25 }],
      triggerMode: 'AlertOnly',
    },
  },
  {
    mint: '7GCihgDB8fe6KNjn2MYtkzZcRjQy3t9GHdC8uHYmW2hr',
    fallbackSymbol: 'POPCAT',
    fallbackName: 'Popcat',
    fallbackImageUrl: 'https://coin-images.coingecko.com/coins/images/33760/large/image.jpg?1702964227',
    decimals: 9,
    uiAmount: 50_000,
    rawBalance: toRawAmount(50_000, 9),
    defaultPlan: null,
  },
  {
    mint: 'MEW1gQWJ3nEXg2qgERiKu7FAFj79PHvQVREQUzScPP5',
    fallbackSymbol: 'MEW',
    fallbackName: 'cat in a dogs world',
    fallbackImageUrl: 'https://coin-images.coingecko.com/coins/images/36440/large/MEW.png?1711442286',
    decimals: 5,
    uiAmount: 8_000_000,
    rawBalance: toRawAmount(8_000_000, 5),
    defaultPlan: null,
  },
];

export type DemoToken = (typeof DEMO_TOKENS)[number];

export function findDemoToken(mint: string) {
  return DEMO_TOKENS.find((t) => t.mint === mint) || null;
}

interface DemoPosition {
  mint: string;
  symbol: string;
  exitCost100Pct: number;
  coinGeckoValueUsd?: number;
  exitProceedsUsd?: number;
  plan?: { defaultSellPct: number } | null;
}

export function buildDemoAlerts(positions: DemoPosition[]) {
  const now = Date.now();
  const sorted = [...positions].sort((a, b) => (b.exitCost100Pct || 0) - (a.exitCost100Pct || 0));
  const alerts = [];

  const top = sorted[0];
  if (top) {
    const cost = Number(top.exitCost100Pct || 0);
    const pct = top.plan?.defaultSellPct || 25;
    alerts.push({
      id: `demo-cost-${top.mint}`,
      mint: top.mint,
      symbol: top.symbol,
      title: `${top.symbol} 100% exit cost is ${cost.toFixed(1)}%`,
      detail: `Live CoinGecko spot $${Number(top.coinGeckoValueUsd || 0).toFixed(0)} vs $${Number(top.exitProceedsUsd || 0).toFixed(0)} real exit · Review ${pct}% slice`,
      ts: now - 4 * 60_000,
      severity: cost >= 8 ? 'Critical' : cost >= 3 ? 'Warning' : 'Info',
      suggestedSellPct: pct,
    });
  }

  const second = sorted[1];
  if (second) {
    const cost = Number(second.exitCost100Pct || 0);
    const pct = second.plan?.defaultSellPct || 25;
    alerts.push({
      id: `demo-watch-${second.mint}`,
      mint: second.mint,
      symbol: second.symbol,
      title: `${second.symbol} exit plan armed`,
      detail: `Current full-exit cost ${cost.toFixed(1)}% · Watching 6h liquidity and slippage every 5 min`,
      ts: now - 38 * 60_000,
      severity: cost >= 6 ? 'Warning' : 'Info',
      suggestedSellPct: pct,
    });
  }

  return alerts;
}
