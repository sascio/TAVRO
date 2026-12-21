// ============================================================================
// TAVRO Edge Function: mint-gift-receipt (handler — fully testable, no side
// effects at import time).
//
// Purpose (verified against client code):
//   SupabaseGiftClient.mintGiftReceipt() POSTs {} with apikey + user JWT and
//   expects MintGiftReceiptEnvelope { payload_b64, signature_b64, kid,
//   entitlement_version }. The app verifies the envelope locally with
//   Es256ReceiptVerifier (core/.../gifts/Es256ReceiptVerifier.kt):
//     * payload_b64 = base64url(utf8(JSON SignedGiftReceipt))
//     * SignedGiftReceipt: { v:1, kid, aud:"tavro", sub:<user uuid>, ver,
//       iat_ms, refresh_after_ms, exp_ms, active_grants[] }
//     * signature_b64 = ES-256 over the ASCII BYTES OF payload_b64
//       (P-256/SHA-256; raw P1363 64-byte or DER accepted by the app)
//
// Security contract:
//   * Caller MUST present a valid Supabase Auth JWT; `sub` is taken ONLY from
//     the verified token — the request body is never read for identity.
//   * Queries run with the service-role key (server-side secret only).
//   * Private signing key lives in function secrets; only the public half is
//     distributed to the app (GIFT_RECEIPT_PUBLIC_KEY).
//   * Re-issue is stateless and safe: receipts carry iat/exp and the account's
//     entitlement_version, so stale or foreign receipts fail verification.
// ============================================================================

export interface MintDeps {
  env: Record<string, string | undefined>;
  fetchImpl: typeof fetch;
  nowMs: () => number;
}

export interface SignedReceiptGrantPayload {
  grant_id: string;
  gift_category: string;
  granted_at_ms: number;
  expires_at_ms: number | null;
  entitlements: unknown[];
}

export interface SignedReceipt {
  v: number;
  kid: string;
  aud: string;
  sub: string;
  ver: number;
  iat_ms: number;
  refresh_after_ms: number;
  exp_ms: number;
  active_grants: SignedReceiptGrantPayload[];
}

export interface MintEnvelope {
  payload_b64: string;
  signature_b64: string;
  kid: string;
  entitlement_version: number;
}

export const RECEIPT_AUD = "tavro";
export const DEFAULT_KID = "v1";
export const REFRESH_AFTER_MS = 15 * 60 * 1000;
export const EXPIRY_MS = 24 * 60 * 60 * 1000;

// ---------------------------------------------------------------------------
// base64url helpers (no padding, URL-safe alphabet — the app decodes with
// java.util.Base64.getUrlDecoder, which rejects standard-alphabet input).
// ---------------------------------------------------------------------------
export function b64urlEncode(bytes: Uint8Array): string {
  let bin = "";
  for (const b of bytes) bin += String.fromCharCode(b);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function b64urlDecode(input: string): Uint8Array<ArrayBuffer> {
  const std = input.replace(/-/g, "+").replace(/_/g, "/");
  const bin = atob(std);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

/** UTF-8 bytes typed as ArrayBuffer-backed (required by WebCrypto BufferSource). */
export function utf8(s: string): Uint8Array<ArrayBuffer> {
  return new TextEncoder().encode(s) as Uint8Array<ArrayBuffer>;
}

// ---------------------------------------------------------------------------
// Receipt construction (pure).
// ---------------------------------------------------------------------------
export function buildReceipt(params: {
  userId: string;
  entitlementVersion: number;
  activeGrants: SignedReceiptGrantPayload[];
  kid?: string;
  nowMs: number;
}): SignedReceipt {
  return {
    v: 1,
    kid: params.kid ?? DEFAULT_KID,
    aud: RECEIPT_AUD,
    sub: params.userId,
    ver: params.entitlementVersion,
    iat_ms: params.nowMs,
    refresh_after_ms: params.nowMs + REFRESH_AFTER_MS,
    exp_ms: params.nowMs + EXPIRY_MS,
    active_grants: params.activeGrants,
  };
}

export function encodePayloadB64(receipt: SignedReceipt): string {
  return b64urlEncode(utf8(JSON.stringify(receipt)));
}

// ---------------------------------------------------------------------------
// ES-256 signing (P-256 / SHA-256). WebCrypto returns IEEE P1363 raw r||s
// (64 bytes), which Es256ReceiptVerifier accepts directly.
// ---------------------------------------------------------------------------
function pemToDer(pem: string): ArrayBuffer {
  const body = pem
    .replace(/-----BEGIN [^-]+-----/g, "")
    .replace(/-----END [^-]+-----/g, "")
    .replace(/\s+/g, "");
  const bin = atob(body);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out.buffer;
}

export class SignerKeyError extends Error {}

export async function signPayloadB64(
  payloadB64: string,
  privateKeyPem: string,
): Promise<string> {
  let key: CryptoKey;
  try {
    key = await crypto.subtle.importKey(
      "pkcs8",
      pemToDer(privateKeyPem),
      { name: "ECDSA", namedCurve: "P-256" },
      false,
      ["sign"],
    );
  } catch (err) {
    throw new SignerKeyError(
      err instanceof Error ? err.message : "invalid private key",
    );
  }
  try {
    const sig = await crypto.subtle.sign(
      { name: "ECDSA", hash: "SHA-256" },
      key,
      utf8(payloadB64), // IMPORTANT: sign the payload_b64 STRING bytes
    );
    return b64urlEncode(new Uint8Array(sig));
  } catch (err) {
    throw new Error(
      `sign failed: ${err instanceof Error ? err.message : String(err)}`,
    );
  }
}

// ---------------------------------------------------------------------------
// Caller authentication. Prefers local HS256 verification when
// SUPABASE_JWT_SECRET is configured (no network hop); otherwise falls back to
// GET /auth/v1/user with the platform-provided anon key.
// ---------------------------------------------------------------------------
async function verifyBearerToken(
  req: Request,
  deps: MintDeps,
): Promise<string | null> {
  const auth = req.headers.get("Authorization") ?? "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
  if (!token) return null;

  const jwtSecret = deps.env.SUPABASE_JWT_SECRET;
  if (jwtSecret) {
    return await verifyLocalJwt(token, jwtSecret, deps.nowMs());
  }

  const url = deps.env.SUPABASE_URL;
  const anonKey = deps.env.SUPABASE_ANON_KEY ?? deps.env.ANON_KEY;
  if (!url || !anonKey) return null;
  try {
    const res = await deps.fetchImpl(`${url.replace(/\/$/, "")}/auth/v1/user`, {
      headers: { apikey: anonKey, Authorization: `Bearer ${token}` },
    });
    if (!res.ok) return null;
    const user = await res.json() as { id?: unknown };
    return typeof user.id === "string" && user.id.length > 0 ? user.id : null;
  } catch {
    return null;
  }
}

export async function verifyLocalJwt(
  token: string,
  secret: string,
  nowMs: number,
): Promise<string | null> {
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [h64, p64, s64] = parts;

  let header: { alg?: unknown };
  let payload: { sub?: unknown; exp?: unknown };
  try {
    header = JSON.parse(new TextDecoder().decode(b64urlDecode(h64)));
    payload = JSON.parse(new TextDecoder().decode(b64urlDecode(p64)));
  } catch {
    return null;
  }
  if (header.alg !== "HS256") return null;

  const key = await crypto.subtle.importKey(
    "raw",
    utf8(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const expected = new Uint8Array(
    await crypto.subtle.sign("HMAC", key, utf8(`${h64}.${p64}`)),
  );
  let provided: Uint8Array;
  try {
    provided = b64urlDecode(s64);
  } catch {
    return null;
  }
  if (provided.length !== expected.length) return null;
  let diff = 0;
  for (let i = 0; i < expected.length; i++) diff |= expected[i] ^ provided[i];
  if (diff !== 0) return null;

  if (typeof payload.exp === "number" && payload.exp * 1000 <= nowMs) return null;
  if (typeof payload.sub !== "string" || payload.sub.length === 0) return null;
  return payload.sub;
}

// ---------------------------------------------------------------------------
// Server-side data access (service role).
// ---------------------------------------------------------------------------
interface GrantRow {
  id: string;
  gift_category: string;
  granted_at_ms: number;
  expires_at_ms: number | null;
  entitlements: unknown[] | null;
}

async function fetchEntitlementVersion(
  userId: string,
  deps: MintDeps,
): Promise<number> {
  const base = deps.env.SUPABASE_URL?.replace(/\/$/, "");
  const serviceKey = deps.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!base || !serviceKey) {
    throw new MintConfigError();
  }
  const res = await deps.fetchImpl(
    `${base}/rest/v1/user_accounts?user_id=eq.${encodeURIComponent(userId)}&select=entitlement_version&limit=1`,
    { headers: { apikey: serviceKey, Authorization: `Bearer ${serviceKey}` } },
  );
  if (!res.ok) throw new MintUpstreamError(`user_accounts HTTP ${res.status}`);
  const rows = await res.json() as Array<{ entitlement_version?: number }>;
  return typeof rows[0]?.entitlement_version === "number"
    ? rows[0].entitlement_version
    : 0;
}

async function fetchActiveGrants(
  userId: string,
  nowMs: number,
  deps: MintDeps,
): Promise<SignedReceiptGrantPayload[]> {
  const base = deps.env.SUPABASE_URL?.replace(/\/$/, "");
  const serviceKey = deps.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!base || !serviceKey) throw new MintConfigError();
  const filter =
    `${base}/rest/v1/gift_grants` +
    `?user_id=eq.${encodeURIComponent(userId)}` +
    `&status=eq.active` +
    `&or=(expires_at_ms.is.null,expires_at_ms.gt.${Math.floor(nowMs)})` +
    `&select=id,gift_category,granted_at_ms,expires_at_ms,entitlements` +
    `&order=granted_at_ms.desc`;
  const res = await deps.fetchImpl(filter, {
    headers: { apikey: serviceKey, Authorization: `Bearer ${serviceKey}` },
  });
  if (!res.ok) throw new MintUpstreamError(`gift_grants HTTP ${res.status}`);
  const rows = await res.json() as GrantRow[];
  return rows.map((r) => ({
    grant_id: r.id,
    gift_category: r.gift_category,
    granted_at_ms: r.granted_at_ms,
    expires_at_ms: r.expires_at_ms ?? null,
    entitlements: r.entitlements ?? [],
  }));
}

class MintConfigError extends Error {}
class MintUpstreamError extends Error {}

function jsonError(status: number, code: string, message: string): Response {
  return new Response(JSON.stringify({ code, message }), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

// ---------------------------------------------------------------------------
// Main handler.
// ---------------------------------------------------------------------------
export async function handleMint(req: Request, deps: MintDeps): Promise<Response> {
  if (req.method !== "POST") {
    return jsonError(405, "METHOD_NOT_ALLOWED", "POST required");
  }

  // NOTE: the body is intentionally never parsed. Identity comes exclusively
  // from the verified JWT — a client-supplied user id can never be trusted.
  const userId = await verifyBearerToken(req, deps);
  if (!userId) {
    return jsonError(401, "GOOGLE_SIGNIN_REQUIRED", "Sign in required");
  }

  try {
    const privateKeyPem = deps.env.GIFT_RECEIPT_PRIVATE_KEY_PEM;
    if (!privateKeyPem) {
      return jsonError(500, "RECEIPT_SIGNER_NOT_CONFIGURED", "Receipt signer not configured");
    }

    const nowMs = deps.nowMs();
    const kid = deps.env.GIFT_RECEIPT_KID || DEFAULT_KID;

    const [entitlementVersion, activeGrants] = await Promise.all([
      fetchEntitlementVersion(userId, deps),
      fetchActiveGrants(userId, nowMs, deps),
    ]);

    const receipt = buildReceipt({
      userId,
      entitlementVersion,
      activeGrants,
      kid,
      nowMs,
    });
    const payloadB64 = encodePayloadB64(receipt);

    let signatureB64: string;
    try {
      signatureB64 = await signPayloadB64(payloadB64, privateKeyPem);
    } catch (err) {
      if (err instanceof SignerKeyError) {
        return jsonError(500, "RECEIPT_SIGNER_MISCONFIGURED", "Receipt signer key invalid");
      }
      return jsonError(500, "RECEIPT_SIGNER_ERROR", "Receipt signing failed");
    }

    const envelope: MintEnvelope = {
      payload_b64: payloadB64,
      signature_b64: signatureB64,
      kid,
      entitlement_version: entitlementVersion,
    };
    return new Response(JSON.stringify(envelope), {
      status: 200,
      headers: { "Content-Type": "application/json" },
    });
  } catch (err) {
    if (err instanceof MintConfigError) {
      return jsonError(500, "RECEIPT_SIGNER_NOT_CONFIGURED", "Server secrets not configured");
    }
    if (err instanceof MintUpstreamError) {
      return jsonError(502, "GIFT_API_ERROR", `Upstream error: ${err.message}`);
    }
    return jsonError(500, "GIFT_API_ERROR", "Unexpected mint failure");
  }
}
