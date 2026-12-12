import { createHmac, randomBytes, timingSafeEqual } from 'node:crypto';
import { address, getAddressEncoder, type Address } from '@solana/kit';
import { verifySignIn } from '@solana/wallet-standard-util';
import { config } from '../config.ts';
import type { PlanStore } from '../storage/plans.ts';

const DOMAIN = 'exyt.erayjs.com';
const LEGACY = 'exyt-api.erayjs.workers.dev';
type WalletDomain = typeof DOMAIN | typeof LEGACY;

export function walletDomain(url: string): WalletDomain | null {
  const { origin, hostname } = new URL(url);
  if (origin === 'https://' + LEGACY) return LEGACY;
  if (origin === 'https://' + DOMAIN || hostname === 'localhost' || hostname === '127.0.0.1') return DOMAIN;
  return null;
}
const CHALLENGE_TTL_MS = 5 * 60_000;
const SESSION_TTL_MS = 30 * 60_000;
const encoder = getAddressEncoder();

type ChallengePayload = Parameters<typeof verifySignIn>[0] & { address: Address; nonce: string };
type TokenClaims =
  | { purpose: 'challenge'; payload: ChallengePayload; expiresAt: number }
  | { purpose: 'session'; domain?: WalletDomain; owner: Address; expiresAt: number };

export function isWalletAuthConfigured() {
  return Buffer.byteLength(config.authSecret) >= 32;
}

function mac(encoded: string) {
  return createHmac('sha256', config.authSecret).update(encoded).digest();
}

function issueToken(claims: TokenClaims) {
  const encoded = Buffer.from(JSON.stringify(claims)).toString('base64url');
  return `${encoded}.${mac(encoded).toString('base64url')}`;
}

function readToken<Purpose extends TokenClaims['purpose']>(token: unknown, purpose: Purpose, now: number) {
  if (!isWalletAuthConfigured() || typeof token !== 'string' || token.length > 2048) return null;
  const encoded = /^([\w-]+)\.([\w-]{43})$/.exec(token);
  if (!encoded) return null;

  const signature = Buffer.from(encoded[2], 'base64url');
  if (signature.length !== 32 || !timingSafeEqual(signature, mac(encoded[1]))) return null;

  try {
    const claims = JSON.parse(Buffer.from(encoded[1], 'base64url').toString('utf8')) as TokenClaims;
    if (claims.purpose !== purpose || claims.expiresAt <= now) return null;
    return claims as Extract<TokenClaims, { purpose: Purpose }>;
  } catch {
    return null;
  }
}

export function createWalletChallenge(owner: unknown, now = Date.now(), domain: WalletDomain = DOMAIN) {
  if (typeof owner !== 'string') return null;
  let wallet;
  try {
    wallet = address(owner);
  } catch {
    return null;
  }

  const expiresAt = now + CHALLENGE_TTL_MS;
  const payload = {
    address: wallet,
    domain,
    uri: `https://${domain}`,
    statement: 'Sign in to exyt to manage your exit plans and notifications.',
    version: '1',
    chainId: 'solana:mainnet',
    nonce: randomBytes(18).toString('hex'),
    issuedAt: new Date(now).toISOString(),
    expirationTime: new Date(expiresAt).toISOString(),
  };
  const challenge = issueToken({ purpose: 'challenge', payload, expiresAt });
  return { challenge, payload };
}

export async function verifyWalletChallenge(
  store: Pick<PlanStore, 'consumeAuthNonce'>,
  body: Record<string, unknown>,
  now = Date.now(),
  domain: WalletDomain = DOMAIN,
) {
  const claims = readToken(body.challenge, 'challenge', now);
  if (!claims || typeof body.signature !== 'string' || typeof body.signedMessage !== 'string') return null;

  const { payload, expiresAt } = claims;
  if (payload.domain !== domain || payload.uri !== `https://${domain}`) return null;
  const signature = Buffer.from(body.signature, 'base64');
  const signedMessage = Buffer.from(body.signedMessage, 'base64');
  if (signature.length !== 64 || signedMessage.length === 0 || signedMessage.length > 2048) return null;

  const verified = verifySignIn(payload, {
    account: { address: payload.address, publicKey: encoder.encode(payload.address), chains: [], features: [] },
    signature,
    signedMessage,
  });
  if (!verified || !await store.consumeAuthNonce(payload.nonce, expiresAt, now)) return null;

  const sessionExpiry = now + SESSION_TTL_MS;
  return {
    token: issueToken({ purpose: 'session', domain, owner: payload.address, expiresAt: sessionExpiry }),
    expiresAt: sessionExpiry,
  };
}

export function getAuthenticatedWallet(authorization: string | undefined, url: string, now = Date.now()) {
  const token = /^Bearer (\S+)$/i.exec(authorization ?? '')?.[1];
  const session = readToken(token, 'session', now);
  // Sessions issued before the migration were valid only on workers.dev.
  return session && (session.domain ?? LEGACY) === walletDomain(url) ? session.owner : null;
}
