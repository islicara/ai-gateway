# ADR 002: Gateway authentication

## Status
Accepted

## Context
Every request through the gateway must be tied to a client so limits can be applied per client.
Clients authenticate with an API key. The gateway must not call Postgres on the request path.

## Decision
- The gateway reads the `X-API-Key` header, computes SHA-256, and looks up `gw:key:{hash}` in Redis.
- Unknown and revoked keys get the same `401` response, so responses do not reveal which keys ever existed.
- If Redis is unreachable or times out (250 ms), the gateway answers `503` (fail closed): without a lookup it cannot establish who the caller is.
- The gateway strips `X-API-Key` and any client-supplied `X-Client-Id` / `X-Client-Plan` headers before forwarding, then sets trusted `X-Client-Id` and `X-Client-Plan` itself. Upstreams can rely on those two headers.
- Every request gets an `X-Request-Id` (kept if the caller sent a well-formed one, generated otherwise), returned in the response and logged.

## Consequences
- Revoking a key takes effect immediately (the control plane deletes the Redis entry).
- `403` is not produced yet: Redis holds no client status. It will appear when client suspension is added (control plane must publish status).
- The hashing helper exists in both control-plane and gateway. Extract it into a shared `common` module when a third consumer appears.
