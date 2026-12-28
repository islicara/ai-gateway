#!/usr/bin/env bash
set -euo pipefail

gateway_url="${GATEWAY_URL:-http://localhost:8090}"
admin_url="${ADMIN_URL:-http://localhost:8081}"
: "${ADMIN_TOKEN:?ADMIN_TOKEN must be set}"

auth_header="Authorization: Bearer ${ADMIN_TOKEN}"
unknown_client="00000000-0000-0000-0000-000000000000"

expect() {
  if [ "$2" != "$3" ]; then
    echo "FAILED: $1 (expected $2, got $3)" >&2
    exit 1
  fi
  echo "ok: $1"
}

status=""
for attempt in $(seq 1 90); do
  status="$(curl -s -o /dev/null -w '%{http_code}' -H "$auth_header" "${admin_url}/admin/clients/${unknown_client}" || true)"
  if [ "$status" = "404" ]; then
    break
  fi
  sleep 2
done
[ "$status" = "404" ] || { echo "the control plane did not become ready (last status $status)" >&2; exit 1; }

client="$(curl -sf -X POST "${admin_url}/admin/clients" -H "$auth_header" -H 'Content-Type: application/json' -d '{"name":"smoke-test","plan":"pro"}')"
client_id="$(printf '%s' "$client" | sed -n 's/.*"id":"\([^"]*\)".*/\1/p')"
key="$(curl -sf -X POST "${admin_url}/admin/clients/${client_id}/keys" -H "$auth_header")"
api_key="$(printf '%s' "$key" | sed -n 's/.*"apiKey":"\([^"]*\)".*/\1/p')"

expect "the admin API rejects a missing token" 401 "$(curl -s -o /dev/null -w '%{http_code}' "${admin_url}/admin/clients/${unknown_client}")"
expect "the gateway rejects a missing key" 401 "$(curl -s -o /dev/null -w '%{http_code}' "${gateway_url}/api/hello")"
expect "the gateway rejects an unknown key" 401 "$(curl -s -o /dev/null -w '%{http_code}' -H 'X-API-Key: gw_unknown' "${gateway_url}/api/hello")"

status=""
for attempt in $(seq 1 30); do
  status="$(curl -s -o /dev/null -w '%{http_code}' -H "X-API-Key: ${api_key}" "${gateway_url}/api/hello" || true)"
  if [ "$status" = "200" ]; then
    break
  fi
  sleep 1
done
expect "the gateway serves a valid key" 200 "$status"

limit="$(curl -s -D - -o /dev/null -H "X-API-Key: ${api_key}" "${gateway_url}/api/hello" | tr -d '\r' | grep -i '^x-ratelimit-limit:' | awk '{print $2}')"
expect "rate limit headers are present" 600 "$limit"

console_url="${CONSOLE_URL:-http://localhost:8088}"
expect "the console serves its page" 200 "$(curl -s -o /dev/null -w '%{http_code}' "${console_url}/")"
expect "the console falls back to index.html for routes" 200 "$(curl -s -o /dev/null -w '%{http_code}' "${console_url}/clients")"
expect "the console proxies the admin API with a token" 200 "$(curl -s -o /dev/null -w '%{http_code}' -H "$auth_header" "${console_url}/admin/plans")"
expect "the console proxies the admin API without a token" 401 "$(curl -s -o /dev/null -w '%{http_code}' "${console_url}/admin/plans")"
csp="$(curl -s -D - -o /dev/null "${console_url}/" | tr -d '\r' | grep -ic '^content-security-policy:' || true)"
expect "the console sends a content security policy" 1 "$csp"
echo "smoke test passed"
