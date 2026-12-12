import { address, createSolanaRpc, isAddress } from '@solana/kit';
import { getPrimarySkrDomain, getSkrDomains, normalizeSkrName, resolveSkrDomain } from '@solana-mobile/skr-domain';
import { SKR_MINT, USDC_MINT, config } from '../config.ts';
import { resilientFetch } from '../lib/http.ts';

const SPL_TOKEN_PROGRAM = 'TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA';
const TOKEN_2022_PROGRAM = 'TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb';
const REVERSE_SKR_TTL_MS = 60 * 60_000;
const SGT_CACHE_TTL_MS = 10 * 60_000;
const FORWARD_MISS_TTL_MS = 60_000;
const MAX_CACHE_ENTRIES = 2_000;

const STABLE_OR_BASE_MINTS = new Set([
  USDC_MINT,
  'Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB', // USDT
]);

let cachedRpcUrl = '';
let cachedRpc: ReturnType<typeof createSolanaRpc> | null = null;
const sgtCache = new Map<string, { hasSgt: boolean; expiresAt: number }>();
const reverseSkrCache = new Map<string, { domain: string | null; expiresAt: number }>();
const forwardMissCache = new Map<string, number>();

function withTimeout<T>(promise: Promise<T>, ms: number, fallback: T): Promise<T> {
  return Promise.race([
    promise,
    new Promise<T>((resolve) => setTimeout(() => resolve(fallback), ms)),
  ]);
}

function getSolanaRpc() {
  if (!cachedRpc || cachedRpcUrl !== config.solanaRpcUrl) {
    cachedRpcUrl = config.solanaRpcUrl;
    cachedRpc = createSolanaRpc(config.solanaRpcUrl);
  }
  return cachedRpc;
}

function pruneMap<V>(map: Map<string, V>) {
  if (map.size < MAX_CACHE_ENTRIES) return;
  const firstKey = map.keys().next().value;
  if (firstKey !== undefined) map.delete(firstKey);
}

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
 * Checks Seeker Genesis Token ownership via @solana-mobile/skr-genesis-token,
 * plus dev SGT_ALLOWLIST support for emulator/judge testing.
 */
export async function checkHasSgt(owner: string) {
  if (!isValidSolanaAddress(owner)) return false;
  if (config.sgtAllowlist.has(owner)) return true;

  const cached = sgtCache.get(owner);
  if (cached && Date.now() < cached.expiresAt) return cached.hasSgt;

  try {
    const { hasSeekerGenesisToken } = await import('@solana-mobile/skr-genesis-token');
    const result = await withTimeout(
      hasSeekerGenesisToken(getSolanaRpc(), address(owner)),
      3_000,
      null as boolean | null,
    );
    if (result === null) return false;
    pruneMap(sgtCache);
    sgtCache.set(owner, { hasSgt: result, expiresAt: Date.now() + SGT_CACHE_TTL_MS });
    return result;
  } catch {
    return false;
  }
}

/**
 * Returns the wallet's $SKR (Solana Mobile) SPL token balance.
 * Reuses already-fetched wallet tokens when available to avoid an extra RPC call.
 */
export async function getSkrBalance(
  owner: string,
  existingTokens?: WalletToken[],
  fetchImpl = fetch,
): Promise<number> {
  if (existingTokens) {
    return existingTokens.find((t) => t.mint === SKR_MINT)?.uiAmount ?? 0;
  }
  if (!isValidSolanaAddress(owner)) return 0;

  try {
    const res = await rpcCall(
      'getTokenAccountsByOwner',
      [owner, { mint: SKR_MINT }, { encoding: 'jsonParsed' }],
      fetchImpl,
    );
    let totalRaw = 0n;
    let decimals = 6;
    for (const acc of res?.value || []) {
      const tokenAmount = acc?.account?.data?.parsed?.info?.tokenAmount;
      if (!tokenAmount) continue;
      decimals = Number(tokenAmount.decimals ?? 6);
      totalRaw += BigInt(tokenAmount.amount || '0');
    }
    return Number(totalRaw) / 10 ** decimals;
  } catch {
    return 0;
  }
}

export function hasUnlimitedPlanAccess(hasSgt: boolean, skrBalance: number): boolean {
  return hasSgt || (config.minSkrForPro > 0 && skrBalance >= config.minSkrForPro);
}

/**
 * Normalizes a .skr domain name or returns null if invalid.
 */
export function parseSkrDomainLabel(input: string): string | null {
  try {
    return normalizeSkrName(input);
  } catch {
    return null;
  }
}

/**
 * Forward lookup: resolves a .skr domain to its current mainnet owner address.
 * Per @solana-mobile/skr-domain guidance, caches misses only and never caches
 * positive address mappings (domains are transferable).
 */
export async function resolveAddressForSkrDomain(label: string): Promise<string | null> {
  const missExpiresAt = forwardMissCache.get(label);
  if (missExpiresAt && Date.now() < missExpiresAt) return null;

  const resolved = await resolveSkrDomain(getSolanaRpc(), label);
  if (!resolved) {
    pruneMap(forwardMissCache);
    forwardMissCache.set(label, Date.now() + FORWARD_MISS_TTL_MS);
    return null;
  }
  forwardMissCache.delete(label);
  return resolved.owner;
}

/**
 * Reverse lookup (strict): resolves a wallet address to its primary .skr domain
 * (or first owned .skr domain). Throws on RPC error so API routes return 503.
 */
export async function resolveSkrDomainStrict(owner: string): Promise<string | null> {
  const now = Date.now();
  const cached = reverseSkrCache.get(owner);
  if (cached && now < cached.expiresAt) return cached.domain;

  const rpc = getSolanaRpc();
  const wallet = address(owner);
  const primary = await getPrimarySkrDomain(rpc, wallet);
  let resolved = primary;
  if (!resolved) {
    try {
      const owned = await getSkrDomains(rpc, wallet);
      resolved = owned[0] ?? null;
    } catch {
      // Some public RPC endpoints disable getProgramAccounts; preserve primary check result.
      resolved = null;
    }
  }

  pruneMap(reverseSkrCache);
  reverseSkrCache.set(owner, { domain: resolved, expiresAt: now + REVERSE_SKR_TTL_MS });
  return resolved;
}

/**
 * Reverse lookup (best-effort for /positions): returns null instead of throwing
 * if RPC is temporarily unavailable so portfolio loading stays resilient.
 */
export async function resolveSkrDomainForAddress(owner: string): Promise<string | null> {
  if (!isValidSolanaAddress(owner)) return null;
  try {
    return await withTimeout(resolveSkrDomainStrict(owner), 1_800, null);
  } catch {
    return null;
  }
}
