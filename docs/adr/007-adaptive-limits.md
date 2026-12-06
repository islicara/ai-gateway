# ADR 007: Adaptive limits

## Status
Accepted

## Context
Anomaly scores (ADR 006) are only useful if they change what a client is allowed to do. The change must be immediate when a client misbehaves, gradual when it recovers, and must never leave a client restricted if the control plane stops.

## Decision
- A scheduled job in the control plane runs at second 5 of every minute. For every client seen in the last 15 minutes (`gw:active`) it scores the last completed minute and updates the client's limit.
- Score to factor: scores up to 0.2 leave the limit unchanged. Above that the reduction grows linearly, so score 1.0 means the minimum factor of 0.1. The factor scales both the plan's requests per minute and its burst, each with a minimum of 1.
- Tightening is immediate. Relaxing is gradual: the factor rises by at most 0.1 per scored minute. When the factor reaches 1.0 the override is deleted.
- The limit is stored at `gw:limit:{clientId}` (rpm, burst, factor, score, minute, updated_at) with a 3 minute expiry that every run refreshes. If the control plane stops, limits return to the plan limits within 3 minutes.
- Each stored limit records the scored minute it came from. The same or an older minute never changes it, so scoring the same minute twice (job, operator or replay) cannot relax a client twice.
- The gateway reads the override inside the token bucket script, so there is no extra Redis round trip and the change is atomic. The override can only lower the plan limits: the script uses the smaller of plan and override. Invalid values are ignored. A tightened limit clamps the bucket immediately.
- `X-RateLimit-Limit` now reports the effective limit.
- Operators can inspect a client with `GET /admin/clients/{id}/limit` and force a score-and-apply with `POST /admin/clients/{id}/limit/refresh?minute=N`.
- Every adjustment increments `controlplane_limit_adjustments_total` with an `action` tag (tightened, held, relaxed, cleared).

## Consequences
- A client that keeps hammering a restricted limit keeps its high score: rejected requests are still counted. A legitimate client that had a burst recovers within about 9 minutes.
- False positives now cost real traffic. M8 measures them on labeled synthetic traffic.
- Detection plus application delay is one to two minutes.
- The limit is per client, not per route.
- One job instance is assumed. Running several would need a lock.
