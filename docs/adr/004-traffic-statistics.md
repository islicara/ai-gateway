# ADR 004: Traffic statistics

## Status
Accepted

## Context
The scorer (M6) needs per-client behavior over time: request volume, error rates, rate-limit hits, latency and how many different paths a client touches. This data must be collected without slowing requests down.

## Decision
- The gateway records one entry per authenticated request into one-minute buckets in Redis: `gw:stats:{clientId}:{minute}` (hash with req, err4xx, err5xx, limited, latency_ms) and `gw:paths:{clientId}:{minute}` (HyperLogLog of raw request paths, without the query string).
- `minute` is the Redis server time in seconds divided by 60, so all gateway instances agree on bucket boundaries.
- A single Lua script updates the counters, the path set and the `gw:active` sorted set (client scored by last-seen second) in one round trip. Entries older than one hour are pruned from `gw:active` on every write.
- Recording happens after the response completes, is never awaited by the request, has a 500 ms timeout, and errors are only logged.
- Buckets expire after one hour.
- Paths longer than 256 characters are truncated before recording.
- The control plane reads the buckets and exposes them at `GET /admin/clients/{id}/stats?minutes=N` (1 to 60, default 5).

## Consequences
- Counts can be slightly low if Redis is slow or unavailable, because dropped records are not retried. The scorer only needs trends, so this is acceptable.
- HyperLogLog gives approximate distinct counts (about 1% error), with constant memory per client per minute.
- Only authenticated traffic is recorded. Attempts with missing or invalid keys are invisible to per-client stats; IP-based tracking is planned for M10.
- Distinct raw paths is a deliberate scraping signal: a client walking `/users/1`, `/users/2`, ... shows up as high path diversity.
