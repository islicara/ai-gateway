# ADR 001: Separate data plane and control plane

## Status
Accepted

## Context
The gateway must add minimal latency to every request. Scoring clients with a
statistical or ML model is comparatively expensive and does not need to run per request.

## Decision
- The gateway (data plane) only reads and writes Redis.
- A control plane service owns persistent data (Postgres) and runs the scorer
  on a schedule, publishing per-client limits to Redis.

## Consequences
- The gateway keeps serving traffic if the control plane or model is down
  (it falls back to the plan's base limit).
- Limits can be up to one scoring interval stale.
- Two deployables instead of one.
