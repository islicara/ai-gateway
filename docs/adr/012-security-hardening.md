# ADR 012: Security hardening

## Status
Accepted. Replaces the "admin endpoints are unauthenticated" limitation recorded in earlier releases.

## Context
The control plane admin API can create clients, issue and revoke API keys, and change what clients may do, and it had no authentication. Metrics and health endpoints shared the public ports. Anyone could send unlimited failing authentication attempts at the gateway, and the client address was never established.

## Decision
- Admin API: every request under `/admin` needs `Authorization: Bearer <token>`. Configuration holds only SHA-256 hashes of accepted tokens (`admin.auth.hashes`, comma separated, for example from the environment variable `ADMIN_AUTH_HASHES`). Several hashes may be active at once, which allows rotation: add the new hash, switch the callers, remove the old hash. Hashes are compared in constant time against every configured hash. The token is 256 random bits, so a fast hash is sufficient. With authentication enabled and no hash configured the service refuses to start. Failures return `401` with `WWW-Authenticate: Bearer`, without saying why.
- Management endpoints (health, probes, Prometheus) move to separate ports: gateway 8091, control plane 8082. The public ports no longer serve them.
- Failed authentication lockout in the gateway: an address with 20 failed authentications (missing or unknown key) within 1 minute is locked for 5 minutes. While locked, requests from that address that would fail authentication get `429` with error `too_many_failed_attempts` and a `Retry-After` header. Requests with a valid key are never affected, so a wrong address attribution cannot lock out legitimate clients. Failures caused by an unavailable Redis (`503`) are not counted. State is in memory per instance and bounded (10,000 addresses, least recently used eviction).
- Client address: the socket address of the request, unless it belongs to a configured trusted proxy range (`gateway.security.trusted-proxies`, CIDR entries). For trusted peers, `X-Forwarded-For` is read from the right and the first entry that is not a trusted proxy is the client. Entries must be literal IP addresses; anything else falls back to the socket address, and host names are never resolved.

## Consequences
- One shared admin token means no per-user identity or audit trail. Anyone who has the token can do everything.
- The admin API and the management ports are protected only by the token and by network placement. They must not be exposed publicly, and TLS must be terminated in front of the services, because tokens and API keys travel in headers.
- Without trusted proxies configured behind a load balancer, all clients appear as the balancer's address. The lockout is built so that this only affects failing requests, but per-address statistics and logs would be wrong.
- Several clients behind one shared address can lock each other out of failing requests, not out of valid ones.
- Lockout state is per instance and lost on restart.
- Database and Redis passwords in the sample configuration are development values and must be supplied through the environment in a real deployment.
