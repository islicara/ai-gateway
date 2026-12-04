# ADR 003: Rate limiting

## Status
Accepted

## Context
Each client has a plan with a sustained rate (requests per minute) and a burst allowance.
Several gateway instances may run at once, so limiter state must be shared and updates atomic.

## Decision
- Token bucket per client. Capacity is the plan burst. Refill is requests_per_minute / 60 tokens per second.
- State lives in Redis at `gw:bucket:{clientId}` (hash: tokens, ts) and is updated by one Lua script, so read, refill and spend are atomic.
- The script uses the Redis server clock, so gateway instances do not need synchronized clocks.
- Bucket keys expire after twice the time needed to refill completely, so idle clients cost no memory.
- Over the limit: `429` with `Retry-After` (whole seconds, at least 1), `X-RateLimit-Limit` and `X-RateLimit-Remaining`.
- The limiter fails open: if it errors or takes longer than 100 ms, the request is admitted and a warning is logged. A limiter problem should not take the API down.

## Consequences
- During a limiter-specific failure (script error, slow call) clients are temporarily not limited. Metrics and alerting for this arrive in M5.
- Authentication still fails closed (ADR 002). Both depend on Redis today, so a complete Redis outage returns 503 from authentication before the limiter runs.
- The limits come from the plan carried in the API key entry. M7 will let the scorer override them through `gw:limit:{clientId}`.
