#!/usr/bin/env bash
set -euo pipefail

target="${1:-deploy/.env}"
token="adm_$(openssl rand -base64 32 | tr '+/' '-_' | tr -d '=\n')"
hash="$(printf '%s' "$token" | openssl dgst -sha256 -hex | sed 's/^.* //')"

printf 'ADMIN_AUTH_HASHES=%s\n' "$hash" > "$target"
echo "Wrote $target. The admin token is printed once and stored nowhere else, keep it safe:" >&2
printf '%s\n' "$token"
