// ============================================================================
// TAVRO Edge Function: mint-gift-receipt — entrypoint.
// All logic lives in handler.ts (unit-tested offline in handler_test.ts).
//
// Required function secrets (dashboard / `supabase secrets set`, NEVER repo):
//   GIFT_RECEIPT_PRIVATE_KEY_PEM   ES-256 (P-256) private key, PKCS#8 PEM
//   GIFT_RECEIPT_KID               optional key id (default "v1")
//   SUPABASE_SERVICE_ROLE_KEY      service-role key (server-side only)
//   SUPABASE_JWT_SECRET            optional: enables local JWT verification
// Platform-injected: SUPABASE_URL, SUPABASE_ANON_KEY (fallback auth path).
// Public half of the key -> app build config GIFT_RECEIPT_PUBLIC_KEY.
// ============================================================================
import { handleMint, type MintDeps } from "./handler.ts";

const deps: MintDeps = {
  env: Deno.env.toObject(),
  fetchImpl: fetch,
  nowMs: () => Date.now(),
};

Deno.serve((req: Request) => handleMint(req, deps));
