export const USDC_MINT = 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v';
export const SKR_MINT = 'SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3';

function integerSetting(name: string, fallback: number) {
  const raw = process.env[name];
  const value = raw?.trim() ? Number(raw) : fallback;
  if (!Number.isSafeInteger(value) || value < 0) {
    throw new Error(`Invalid integer setting: ${name}`);
  }
  return value;
}

const coingeckoApiKey = process.env.COINGECKO_API_KEY?.trim() || '';
const requestedCoinGeckoPlan = (process.env.COINGECKO_PLAN || 'pro').trim().toLowerCase();
if (!['pro', 'demo', 'keyless'].includes(requestedCoinGeckoPlan)) {
  throw new Error('COINGECKO_PLAN must be pro, demo or keyless');
}

export const config = {
  solanaRpcUrl: process.env.SOLANA_RPC_URL || 'https://api.mainnet-beta.solana.com',
  coingeckoApiKey,
  coingeckoPlan: coingeckoApiKey ? requestedCoinGeckoPlan : 'keyless',
  jupiterApiKey: process.env.JUPITER_API_KEY || '',
  jupiterBaseUrl: (process.env.JUPITER_BASE_URL || 'https://api.jup.ag/swap/v2').replace(/\/$/, ''),
  adminToken: process.env.ADMIN_TOKEN || '',
  authSecret: process.env.AUTH_SECRET || '',
  sgtAllowlist: new Set(
    (process.env.SGT_ALLOWLIST || '')
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean),
  ),
  maxPlansFree: integerSetting('MAX_PLANS_FREE', 2),
  maxPlansGlobal: integerSetting('MAX_PLANS_GLOBAL', 200),
  minSkrForPro: integerSetting('MIN_SKR_FOR_PRO', 100),
};
