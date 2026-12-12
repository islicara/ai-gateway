#!/usr/bin/env bash
set -euo pipefail

target="${1:-deploy/.env}"
if [ -e "$target" ] && [ "${FORCE:-}" != "1" ]; then
  echo "$target already exists. Running this again creates a new token and invalidates the old one. Set FORCE=1 to replace it, then recreate the services." >&2
  exit 1
fi

token="adm_$(openssl rand -base64 32 | tr '+/' '-_' | tr -d '=\n')"
hash="$(printf '%s' "$token" | openssl dgst -sha256 -hex | sed 's/^.* //')"

printf 'ADMIN_AUTH_HASHES=%s\n' "$hash" > "$target"
echo "Wrote $target. The admin token is printed once and stored nowhere else, keep it safe:" >&2
printf '%s\n' "$token"
