import { isAddress } from '@solana/kit';
import { USDC_MINT, config } from '../config.ts';
import { resilientFetch } from '../lib/http.ts';

const SPL_TOKEN_PROGRAM = 'TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA';
const TOKEN_2022_PROGRAM = 'TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb';

const STABLE_OR_BASE_MINTS = new Set([
  USDC_MINT,
  'Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB', // USDT
]);

export interface WalletToken {
  mint: string;
  decimals: number;
  rawBalance: string;
  uiAmount: number;
}

interface TokenAccount {
  account?: { data?: { parsed?: { info?: {
    mint?: string;
    tokenAmount?: { decimals?: number; amount?: string };
  } } } };
}

interface TokenAccountResponse {
  error?: { message?: string };
  result?: { value?: TokenAccount[] };
}

export function isValidSolanaAddress(value: unknown): value is string {
  return typeof value === 'string' && isAddress(value);
}

async function rpcCall(method: string, params: unknown[], fetchImpl = fetch) {
  const res = await resilientFetch(
    config.solanaRpcUrl,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ jsonrpc: '2.0', id: 1, method, params }),
    },
    { timeoutMs: 8_000, retries: 2, fetchImpl },
  );
  if (!res.ok) {
    throw new Error(`Solana RPC HTTP ${res.status}`);
  }
  const json = await res.json<TokenAccountResponse>();
  if (json.error) {
    throw new Error(json.error.message || 'Solana RPC error');
  }
  return json.result;
}

/**
 * Returns non-zero fungible SPL + Token-2022 token balances for a wallet.
 */
export async function getWalletTokens(owner: string, fetchImpl = fetch) {
  if (!isValidSolanaAddress(owner)) {
    throw new Error('Invalid Solana wallet address');
  }

  const [splRes, t22Res] = await Promise.all([
    rpcCall(
      'getTokenAccountsByOwner',
      [owner, { programId: SPL_TOKEN_PROGRAM }, { encoding: 'jsonParsed' }],
      fetchImpl,
    ),
    rpcCall(
      'getTokenAccountsByOwner',
      [owner, { programId: TOKEN_2022_PROGRAM }, { encoding: 'jsonParsed' }],
      fetchImpl,
    ),
  ]);

  const byMint = new Map<string, WalletToken>();
  const allAccounts = [...(splRes?.value || []), ...(t22Res?.value || [])];

  for (const acc of allAccounts) {
    const info = acc?.account?.data?.parsed?.info;
    const tokenAmount = info?.tokenAmount;
    const mint = info?.mint;
    if (!mint || !tokenAmount) continue;
    const decimals = Number(tokenAmount.decimals || 0);
    const raw = BigInt(tokenAmount.amount || '0');
    // Skip NFTs (decimals == 0), zero balances, and stablecoins
    if (decimals === 0 || raw <= 0n || STABLE_OR_BASE_MINTS.has(mint)) continue;

    const prev = byMint.get(mint);
    const nextRaw = (prev ? BigInt(prev.rawBalance) : 0n) + raw;
    byMint.set(mint, {
      mint,
      decimals,
      rawBalance: nextRaw.toString(),
      uiAmount: Number(nextRaw) / 10 ** decimals,
    });
  }

  return Array.from(byMint.values());
}

/**
 * Checks Seeker Genesis Token ownership via @solana-mobile/skr-genesis-token when installed,
 * plus dev SGT_ALLOWLIST support for emulator/judge testing.
 */
export async function checkHasSgt(owner: string) {
  if (!isValidSolanaAddress(owner)) return false;
  if (config.sgtAllowlist.has(owner)) return true;

  try {
    const [{ hasSeekerGenesisToken }, { address, createSolanaRpc }] = await Promise.all([
      import('@solana-mobile/skr-genesis-token'),
      import('@solana/kit'),
    ]);
    const rpc = createSolanaRpc(config.solanaRpcUrl);
    return await hasSeekerGenesisToken(rpc, address(owner));
  } catch {
    // Official package not installed yet or RPC unavailable
    return false;
  }
}
