import crypto from 'node:crypto';
import { resilientFetch } from '../lib/http.ts';

interface ServiceAccount {
  projectId: string;
  client_email: string;
  private_key: string;
  token_uri?: string;
}

export interface PushMessage {
  fcmToken: string;
  alert: {
    mint: string;
    symbol: string;
    suggestedSellPct: number;
    title: string;
    detail: string;
    severity: string;
  };
  deepLink: string;
  openSell?: boolean;
  preview?: boolean;
  walletTag?: string;
}

let cachedToken: { accessToken: string; expiresAtMs: number } | null = null;

function base64Url(input: string | Buffer) {
  return Buffer.from(input)
    .toString('base64')
    .replace(/=/g, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
}

function loadServiceAccount(): ServiceAccount | null {
  const inlineJson = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!inlineJson) return null;
  try {
    const account = JSON.parse(inlineJson);
    const projectId = process.env.FCM_PROJECT_ID || account?.project_id;
    if (typeof account?.client_email !== 'string' || typeof account.private_key !== 'string' ||
        typeof projectId !== 'string' || !/^[A-Za-z0-9_-]+$/.test(projectId)) return null;
    return { ...account, projectId };
  } catch {
    return null;
  }
}

export function isFcmConfigured() {
  return Boolean(loadServiceAccount());
}

async function getAccessToken(serviceAccount: ServiceAccount, fetchImpl = fetch) {
  const now = Date.now();
  if (cachedToken && now < cachedToken.expiresAtMs - 60_000) {
    return cachedToken.accessToken;
  }

  const iat = Math.floor(now / 1000);
  const exp = iat + 3600;
  const header = base64Url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const claim = base64Url(
    JSON.stringify({
      iss: serviceAccount.client_email,
      scope: 'https://www.googleapis.com/auth/firebase.messaging',
      aud: serviceAccount.token_uri || 'https://oauth2.googleapis.com/token',
      iat,
      exp,
    }),
  );

  const unsigned = `${header}.${claim}`;
  const signer = crypto.createSign('RSA-SHA256');
  signer.update(unsigned);
  const signature = base64Url(signer.sign(serviceAccount.private_key));
  const assertion = `${unsigned}.${signature}`;

  const tokenUri = serviceAccount.token_uri || 'https://oauth2.googleapis.com/token';
  const res = await resilientFetch(tokenUri, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion,
    }),
  }, { fetchImpl, retries: 1 });

  if (!res.ok) {
    throw new Error(`FCM OAuth token exchange failed (${res.status})`);
  }
  const json = await res.json<{ access_token?: string; expires_in?: number }>();
  if (typeof json.access_token !== 'string' || !json.access_token) {
    throw new Error('FCM OAuth token response did not include an access token');
  }
  cachedToken = {
    accessToken: json.access_token,
    expiresAtMs: now + Number(json.expires_in || 3600) * 1000,
  };
  return cachedToken.accessToken;
}

/**
 * Sends a high-priority data-only FCM HTTP v1 push so Android always invokes
 * ExitPlanMessagingService.onMessageReceived (even when backgrounded/killed)
 * and renders a lock-screen notification opening exitplan://sell?...
 */
export async function sendFcmAlert(
  { fcmToken, alert, deepLink, openSell = true, walletTag, preview = false }: PushMessage,
  fetchImpl = fetch,
) {
  const serviceAccount = loadServiceAccount();
  if (!serviceAccount) {
    return { sent: false, reason: 'FCM service account not configured' };
  }

  const accessToken = await getAccessToken(serviceAccount, fetchImpl);
  const url = `https://fcm.googleapis.com/v1/projects/${serviceAccount.projectId}/messages:send`;

  const payload = {
    message: {
      token: fcmToken,
      android: {
        priority: 'HIGH',
        ttl: '300s',
      },
      data: {
        mint: String(alert.mint || ''),
        symbol: String(alert.symbol || ''),
        pct: String(alert.suggestedSellPct || 25),
        title: String(alert.title || 'exyt alert'),
        detail: String(alert.detail || ''),
        severity: String(alert.severity || 'Critical'),
        deepLink: String(deepLink || ''),
        openSell: String(openSell),
        preview: String(preview),
        walletTag: walletTag ?? "",
      },
    },
  };

  const res = await resilientFetch(url, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(payload),
  }, { fetchImpl, retries: 0 });

  const text = await res.text();
  if (!res.ok) {
    throw new Error(`FCM send failed (${res.status}): ${text.slice(0, 200)}`);
  }
  return { sent: true, response: JSON.parse(text) };
}
