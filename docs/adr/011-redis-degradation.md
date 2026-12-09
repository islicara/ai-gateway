# ADR 011: Graceful degradation when Redis is slow or down

## Status
Accepted. Amends ADR 002 (authentication fails closed), ADR 003 (the limiter fails open) and ADR 010 (readiness includes Redis).

## Context
Every request depends on Redis three times: the API key lookup, the token bucket script and the traffic statistics. Before this change a Redis problem meant either rejecting every request after a 250 ms wait or removing rate limiting entirely, and every request paid the timeout.

## Decision
- One guard wraps every gateway Redis call: a timeout plus a circuit breaker (window of 10 calls, at least 5 calls and 50% failures to open, 5 seconds open, 2 trial calls). While the guard is open, Redis calls fail immediately instead of waiting for their timeouts. Timeouts: key lookup 250 ms, limiter script 100 ms, statistics 400 ms. The Redis client timeouts are 1 second.
- Authentication: Redis stays the source of truth and is always asked first. Every successful lookup refreshes an in-memory cache of verified keys (10,000 entries, least recently used eviction). If Redis cannot answer, a key verified within the last 5 minutes authenticates from the cache. Other keys get `503` with `auth_unavailable`. If Redis answers that a key does not exist, the entry is removed from the cache, so revocation is immediate while Redis is reachable.
- Rate limiting: if the Redis limiter cannot answer, an in-memory token bucket enforces the client's plan limits on this instance (10,000 clients, least recently used eviction). It answers `429` with `Retry-After` like the Redis limiter, but omits the `X-RateLimit-*` headers. The filter-level fail open remains only as a last resort.
- Traffic statistics are skipped while the guard is open and counted in `gateway.stats.dropped`.
- Readiness no longer includes Redis, so an instance that can serve in degraded mode stays in rotation. Redis health remains part of `/actuator/health`.
- Logging during an outage is throttled to one warning per component every 10 seconds.
- Metrics: `gateway.redis.circuit.state` (0 closed, 1 half-open, 2 open), `gateway.redis.fallbacks` with tag `component` (`auth_cache` or `ratelimit`), and the rate limit decision counter gains the results `fallback_allowed` and `fallback_rejected`.

## Consequences
- During an outage, a key that was revoked in the last 5 minutes may still authenticate on instances that verified it recently. A key created during the outage does not work until Redis is back.
- Local limits are per instance, so the aggregate limit is N times the plan limit with N instances, and adaptive restrictions are not applied during the outage. Clients that had been restricted regain their full plan limit until Redis returns.
- Traffic statistics have a gap, and the scorer treats the missing minutes as idle.
- Cache entries and local buckets live in memory only and are lost on restart.
- The guard is per instance, shared by lookups, the limiter and statistics. A persistent error in one of them can open it for all three.
