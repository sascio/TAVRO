// ============================================================================
// TAVRO mint-gift-receipt — offline Deno tests (no network, no secrets).
// Run: deno test supabase/functions/mint-gift-receipt/
// Covers: base64url contract, receipt claims, ES-256 sign/verify (incl. the
// app's "sign the payload_b64 string" rule and wrong-key rejection), JWT
// verification (valid/tampered/expired/alg), and handleMint authorization +
// end-to-end envelope production with mocked upstreams.
// ============================================================================
import {
  assert,
  assertEquals,
  assertFalse,
  assertStringIncludes,
} from "jsr:@std/assert@1";
import {
  b64urlDecode,
  b64urlEncode,
  buildReceipt,
  encodePayloadB64,
  handleMint,
  signPayloadB64,
  verifyLocalJwt,
  type MintDeps,
  type SignedReceipt,
} from "./handler.ts";

// ---------------------------------------------------------------------------
// Crypto fixtures
// ---------------------------------------------------------------------------
async function generateEs256Pair(): Promise<{
  privatePem: string;
  publicPem: string;
  publicKey: CryptoKey;
}> {
  const pair = await crypto.subtle.generateKey(
    { name: "ECDSA", namedCurve: "P-256" },
    true,
    ["sign", "verify"],
  );
  const pkcs8 = await crypto.subtle.exportKey("pkcs8", pair.privateKey);
  const spki = await crypto.subtle.exportKey("spki", pair.publicKey);
  return {
    privatePem: toPem(pkcs8, "PRIVATE KEY"),
    publicPem: toPem(spki, "PUBLIC KEY"),
    publicKey: pair.publicKey,
  };
}

function toPem(der: ArrayBuffer, label: string): string {
  const bytes = new Uint8Array(der);
  let bin = "";
  for (const b of bytes) bin += String.fromCharCode(b);
  const b64 = btoa(bin);
  const lines = (b64.match(/.{1,64}/g) ?? []).join("\n");
  return `-----BEGIN ${label}-----\n${lines}\n-----END ${label}-----\n`;
}

async function makeHs256Jwt(
  payload: Record<string, unknown>,
  secret: string,
): Promise<string> {
  const h = b64urlEncode(
    new TextEncoder().encode(JSON.stringify({ alg: "HS256", typ: "JWT" })),
  );
  const p = b64urlEncode(new TextEncoder().encode(JSON.stringify(payload)));
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = new Uint8Array(
    await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(`${h}.${p}`)),
  );
  return `${h}.${p}.${b64urlEncode(sig)}`;
}

function mockFetch(
  handler: (url: string, init?: RequestInit) => Response | Promise<Response>,
): typeof fetch {
  return ((input: RequestInfo | URL, init?: RequestInit) => {
    const url = typeof input === "string"
      ? input
      : input instanceof URL
      ? input.toString()
      : input.url;
    return Promise.resolve(handler(url, init));
  }) as typeof fetch;
}

const NOW = 1_800_000_000_000;
const UID = "aaaaaaaa-0000-4000-8000-000000000001";

// ---------------------------------------------------------------------------
// base64url contract
// ---------------------------------------------------------------------------
Deno.test("b64url roundtrip uses URL-safe alphabet without padding", () => {
  const data = new Uint8Array([0xfb, 0xff, 0x00, 0x3e, 0x3f, 0xc0]);
  const enc = b64urlEncode(data);
  assertFalse(/[+/=]/.test(enc), `unexpected standard-alphabet char in ${enc}`);
  const dec = b64urlDecode(enc);
  assertEquals(Array.from(dec), Array.from(data));
});

// ---------------------------------------------------------------------------
// Receipt claims (must satisfy Es256ReceiptVerifier.kt)
// ---------------------------------------------------------------------------
Deno.test("buildReceipt produces app-verifiable claims", () => {
  const receipt = buildReceipt({
    userId: UID,
    entitlementVersion: 7,
    activeGrants: [{
      grant_id: "g1",
      gift_category: "goodwill",
      granted_at_ms: NOW - 1000,
      expires_at_ms: null,
      entitlements: [{ kind: "feature", key: "f1" }],
    }],
    kid: "k1",
    nowMs: NOW,
  });

  assertEquals(receipt.v, 1);
  assertEquals(receipt.aud, "tavro"); // verifier rejects anything else
  assertEquals(receipt.sub, UID);
  assertEquals(receipt.ver, 7);
  assertEquals(receipt.iat_ms, NOW);
  assertEquals(receipt.refresh_after_ms, NOW + 15 * 60_000);
  assertEquals(receipt.exp_ms, NOW + 24 * 3600_000);
  assertEquals(receipt.active_grants.length, 1);
  assertEquals(receipt.kid, "k1");
});

Deno.test("encodePayloadB64 is base64url of the JSON and parses back", async () => {
  const receipt = buildReceipt({
    userId: UID,
    entitlementVersion: 1,
    activeGrants: [],
    nowMs: NOW,
  });
  const payloadB64 = encodePayloadB64(receipt);
  assertFalse(/[+/=]/.test(payloadB64));
  const decoded = JSON.parse(
    new TextDecoder().decode(b64urlDecode(payloadB64)),
  ) as SignedReceipt;
  assertEquals(decoded.aud, "tavro");
  assertEquals(decoded.sub, UID);
});

// ---------------------------------------------------------------------------
// ES-256: the app verifies `signature` over the payload_b64 STRING bytes.
// ---------------------------------------------------------------------------
Deno.test("signPayloadB64 produces P1363 signature the app can verify", async () => {
  const { privatePem, publicKey } = await generateEs256Pair();
  const receipt = buildReceipt({
    userId: UID,
    entitlementVersion: 3,
    activeGrants: [],
    nowMs: NOW,
  });
  const payloadB64 = encodePayloadB64(receipt);
  const sigB64 = await signPayloadB64(payloadB64, privatePem);
  const sig = b64urlDecode(sigB64);
  assertEquals(sig.byteLength, 64, "expected raw P1363 (r||s) length");

  const ok = await crypto.subtle.verify(
    { name: "ECDSA", hash: "SHA-256" },
    publicKey,
    sig,
    new TextEncoder().encode(payloadB64), // ASCII of payload_b64 — mirrors app
  );
  assert(ok, "signature must verify against the configured public key");

  // Wrong message (decoded payload instead of payload_b64) must FAIL — this
  // is exactly the app's stricter behavior we must not break.
  const wrongMsg = await crypto.subtle.verify(
    { name: "ECDSA", hash: "SHA-256" },
    publicKey,
    sig,
    new TextEncoder().encode(JSON.stringify(receipt)),
  );
  assertFalse(wrongMsg, "signing the wrong byte sequence must not verify");

  // A foreign key must not verify (fraud detection).
  const other = await generateEs256Pair();
  const foreign = await crypto.subtle.verify(
    { name: "ECDSA", hash: "SHA-256" },
    other.publicKey,
    sig,
    new TextEncoder().encode(payloadB64),
  );
  assertFalse(foreign, "receipt signed by another key must be rejected");
});

Deno.test("signPayloadB64 rejects malformed keys", async () => {
  let threw = false;
  try {
    await signPayloadB64("abc", "-----BEGIN PRIVATE KEY-----\nZm9v\n-----END PRIVATE KEY-----\n");
  } catch {
    threw = true;
  }
  assert(threw, "invalid key material must throw (maps to RECEIPT_SIGNER_MISCONFIGURED)");
});

// ---------------------------------------------------------------------------
// Local JWT verification
// ---------------------------------------------------------------------------
Deno.test("verifyLocalJwt accepts valid HS256 and rejects tampering/expiry", async () => {
  const secret = "test-jwt-secret";
  const good = await makeHs256Jwt(
    { sub: UID, exp: Math.floor(NOW / 1000) + 60, iat: Math.floor(NOW / 1000) },
    secret,
  );
  assertEquals(await verifyLocalJwt(good, secret, NOW), UID);

  // Tampered signature.
  const parts = good.split(".");
  const tampered = `${parts[0]}.${parts[1]}.${b64urlEncode(new Uint8Array(64))}`;
  assertEquals(await verifyLocalJwt(tampered, secret, NOW), null);

  // Expired.
  const expired = await makeHs256Jwt(
    { sub: UID, exp: Math.floor(NOW / 1000) - 5 },
    secret,
  );
  assertEquals(await verifyLocalJwt(expired, secret, NOW), null);

  // Wrong secret.
  assertEquals(await verifyLocalJwt(good, "other-secret", NOW), null);

  // Wrong algorithm claim.
  const weird = `${b64urlEncode(new TextEncoder().encode(JSON.stringify({ alg: "none" })))}.${parts[1]}.${parts[2]}`;
  assertEquals(await verifyLocalJwt(weird, secret, NOW), null);
});

// ---------------------------------------------------------------------------
// handleMint — authorization first, then envelope.
// ---------------------------------------------------------------------------
function baseEnv(overrides: Record<string, string | undefined> = {}) {
  return {
    SUPABASE_URL: "https://example.supabase.co",
    SUPABASE_ANON_KEY: "anon-key",
    SUPABASE_SERVICE_ROLE_KEY: "service-key",
    SUPABASE_JWT_SECRET: "jwt-secret",
    GIFT_RECEIPT_PRIVATE_KEY_PEM: "",
    GIFT_RECEIPT_KID: "v1",
    ...overrides,
  };
}

function upstreamMock(opts?: { grantsFail?: boolean }) {
  return mockFetch((url) => {
    if (url.includes("/rest/v1/user_accounts")) {
      return Response.json([{ entitlement_version: 42 }]);
    }
    if (url.includes("/rest/v1/gift_grants")) {
      if (opts?.grantsFail) {
        return new Response("boom", { status: 500 });
      }
      assertStringIncludes(url, "status=eq.active");
      assertStringIncludes(url, `user_id=eq.${UID}`);
      return Response.json([
        {
          id: "g1",
          gift_category: "goodwill",
          granted_at_ms: NOW - 5000,
          expires_at_ms: null,
          entitlements: [{ kind: "feature", key: "f1" }],
        },
        {
          id: "g2",
          gift_category: "supporter",
          granted_at_ms: NOW - 9000,
          expires_at_ms: NOW + 1000,
          entitlements: [],
        },
      ]);
    }
    return new Response("not found", { status: 404 });
  });
}

function postRequest(token?: string, body = "{}"): Request {
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  if (token) headers.Authorization = `Bearer ${token}`;
  // Identity-in-body attack: a user id inside the body MUST be ignored.
  return new Request("https://example.supabase.co/functions/v1/mint-gift-receipt", {
    method: "POST",
    headers,
    body,
  });
}

Deno.test("handleMint: method + missing/invalid auth are rejected", async () => {
  const deps: MintDeps = { env: baseEnv(), fetchImpl: upstreamMock(), nowMs: () => NOW };

  const get = await handleMint(
    new Request("https://x", { method: "GET" }),
    deps,
  );
  assertEquals(get.status, 405);

  const anon = await handleMint(postRequest(), deps);
  assertEquals(anon.status, 401);
  assertEquals(((await anon.json()) as { code: string }).code, "GOOGLE_SIGNIN_REQUIRED");

  const bad = await handleMint(postRequest("a.b.c"), deps);
  assertEquals(bad.status, 401);
});

Deno.test("handleMint: happy path ignores body identity and returns verifiable envelope", async () => {
  const { privatePem, publicPem } = await generateEs256Pair();
  const deps: MintDeps = {
    env: baseEnv({ GIFT_RECEIPT_PRIVATE_KEY_PEM: privatePem, GIFT_RECEIPT_KID: "tavro-1" }),
    fetchImpl: upstreamMock(),
    nowMs: () => NOW,
  };
  const token = await makeHs256Jwt(
    { sub: UID, exp: Math.floor(NOW / 1000) + 300 },
    "jwt-secret",
  );
  // Body claims to be a DIFFERENT user — must be ignored entirely.
  const res = await handleMint(
    postRequest(token, JSON.stringify({ user_id: "bbbbbbbb-0000-4000-8000-000000000009" })),
    deps,
  );
  assertEquals(res.status, 200);
  const env = await res.json() as {
    payload_b64: string;
    signature_b64: string;
    kid: string;
    entitlement_version: number;
  };
  assertEquals(env.kid, "tavro-1");
  assertEquals(env.entitlement_version, 42);

  const receipt = JSON.parse(
    new TextDecoder().decode(b64urlDecode(env.payload_b64)),
  ) as SignedReceipt;
  assertEquals(receipt.sub, UID, "sub must come from the JWT, never the body");
  assertEquals(receipt.aud, "tavro");
  assertEquals(receipt.ver, 42);
  assertEquals(receipt.active_grants.length, 2);
  assertEquals(receipt.active_grants[0].grant_id, "g1");

  // Verify signature with the configured public key (app-side algorithm).
  const pubDer = pemToArrayBuffer(publicPem);
  const key = await crypto.subtle.importKey(
    "spki",
    pubDer,
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["verify"],
  );
  const ok = await crypto.subtle.verify(
    { name: "ECDSA", hash: "SHA-256" },
    key,
    b64urlDecode(env.signature_b64),
    new TextEncoder().encode(env.payload_b64),
  );
  assert(ok, "envelope signature must verify");
});

Deno.test("handleMint: missing signer key and upstream failures are mapped", async () => {
  const token = await makeHs256Jwt(
    { sub: UID, exp: Math.floor(NOW / 1000) + 300 },
    "jwt-secret",
  );

  const noKey: MintDeps = {
    env: baseEnv({ GIFT_RECEIPT_PRIVATE_KEY_PEM: "" }),
    fetchImpl: upstreamMock(),
    nowMs: () => NOW,
  };
  const r1 = await handleMint(postRequest(token), noKey);
  assertEquals(r1.status, 500);
  assertEquals(((await r1.json()) as { code: string }).code, "RECEIPT_SIGNER_NOT_CONFIGURED");

  const noService: MintDeps = {
    env: baseEnv({ SUPABASE_SERVICE_ROLE_KEY: undefined }),
    fetchImpl: upstreamMock(),
    nowMs: () => NOW,
  };
  const r2 = await handleMint(postRequest(token), noService);
  assertEquals(r2.status, 500);
  assertEquals(((await r2.json()) as { code: string }).code, "RECEIPT_SIGNER_NOT_CONFIGURED");

  const { privatePem } = await generateEs256Pair();
  const failing: MintDeps = {
    env: baseEnv({ GIFT_RECEIPT_PRIVATE_KEY_PEM: privatePem }),
    fetchImpl: upstreamMock({ grantsFail: true }),
    nowMs: () => NOW,
  };
  const r3 = await handleMint(postRequest(token), failing);
  assertEquals(r3.status, 502);
  assertEquals(((await r3.json()) as { code: string }).code, "GIFT_API_ERROR");
});

Deno.test("handleMint: falls back to /auth/v1/user when JWT secret absent", async () => {
  const { privatePem } = await generateEs256Pair();
  let userCalls = 0;
  const fetchImpl = mockFetch((url) => {
    if (url.includes("/auth/v1/user")) {
      userCalls++;
      return Response.json({ id: UID });
    }
    return upstreamMock()(url);
  });
  const deps: MintDeps = {
    env: baseEnv({
      SUPABASE_JWT_SECRET: undefined,
      GIFT_RECEIPT_PRIVATE_KEY_PEM: privatePem,
    }),
    fetchImpl,
    nowMs: () => NOW,
  };

  const okRes = await handleMint(postRequest("some.remote.verified.token"), deps);
  assertEquals(okRes.status, 200);
  assertEquals(userCalls, 1);

  const badFetch = mockFetch((url) => {
    if (url.includes("/auth/v1/user")) return new Response("nope", { status: 401 });
    return upstreamMock()(url);
  });
  const deps2: MintDeps = { ...deps, fetchImpl: badFetch };
  const noRes = await handleMint(postRequest("invalid.token.here"), deps2);
  assertEquals(noRes.status, 401);
});

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const body = pem
    .replace(/-----BEGIN [^-]+-----/g, "")
    .replace(/-----END [^-]+-----/g, "")
    .replace(/\s+/g, "");
  const bin = atob(body);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out.buffer;
}
