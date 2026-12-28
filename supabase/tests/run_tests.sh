#!/usr/bin/env bash
# ============================================================================
# TAVRO Supabase phase-1 test runner (CI / local PostgreSQL).
# Applies the test-only bootstrap, then every migration in order, then each
# supabase/tests/test_*.sql file. Any failure exits non-zero.
#
# Usage:
#   TEST_DATABASE_URL=postgres://user:pass@host:5432/tavro_test \
#     supabase/tests/run_tests.sh
# ============================================================================
set -euo pipefail

cd "$(dirname "$0")/../.."

PSQL_URL="${TEST_DATABASE_URL:-postgres://postgres:postgres@127.0.0.1:5432/tavro_test}"

echo "== bootstrap (test-only environment) =="
psql "$PSQL_URL" -v ON_ERROR_STOP=1 -q -f supabase/tests/bootstrap_test_env.sql

echo "== migrations =="
for f in supabase/migrations/*.sql; do
  echo "  applying $f"
  psql "$PSQL_URL" -v ON_ERROR_STOP=1 -q -f "$f"
done

# Fresh test data on every run: migrations are idempotent, but the test
# fixtures assume a clean slate (CI also gets a brand-new database per job;
# this keeps local re-runs identical).
echo "== reset test data =="
psql "$PSQL_URL" -v ON_ERROR_STOP=1 -q <<'SQL'
truncate table
  public.profiles,
  public.user_accounts,
  public.user_settings,
  public.playback_history,
  public.watchlist,
  public.user_playlists,
  public.user_addons,
  public.gift_definitions,
  public.gift_codes,
  public.gift_grants,
  public.bmac_supporters,
  public.cosmetic_catalog_items,
  auth.users
restart identity cascade;
SQL

echo "== tests =="
fail=0
for t in supabase/tests/test_*.sql; do
  echo "  running $t"
  if psql "$PSQL_URL" -v ON_ERROR_STOP=1 -q -f "$t"; then
    echo "  PASS $t"
  else
    echo "  FAIL $t"
    fail=1
  fi
done

if [ "$fail" -ne 0 ]; then
  echo "== RESULT: FAILED =="
  exit 1
fi
echo "== RESULT: ALL PASSED =="
