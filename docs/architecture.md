# Architecture

## Components

```mermaid
flowchart LR
  Client([API client]) -->|X-API-Key| GW[Gateway :8090]
  Admin([Operator]) -->|Bearer token| CP[Control plane :8081]
  GW --> Redis[(Redis)]
  GW --> Upstream[Upstream service]
  CP --> PG[(Postgres)]
  CP --> Redis
  Prom[Prometheus] --> GW
  Prom --> CP
  Graf[Grafana] --> Prom
```

- **Gateway** (data plane): authenticates API keys, enforces rate limits, records statistics, protects the upstream. It only talks to Redis, never to Postgres.
- **Control plane**: owns clients and keys in Postgres, publishes them to Redis, scores client behavior every minute, writes adaptive limits and repairs Redis from Postgres.
- **Redis** holds the derived state: key copies, token buckets, per-minute statistics, baselines and limits.
- **Prometheus and Grafana** provide metrics and dashboards. Health and metrics endpoints are served on separate management ports.

## Life of a request

```mermaid
sequenceDiagram
  participant C as Client
  participant G as Gateway
  participant R as Redis
  participant U as Upstream
  C->>G: request with X-API-Key
  G->>R: look up the key hash
  R-->>G: client, plan and limits
  G->>R: token bucket script
  R-->>G: allowed, or retry after
  G->>U: forward with X-Client-Id and X-Client-Plan
  U-->>G: response
  G-->>C: response
  G--)R: record statistics (asynchronous)
```

Filters run in this order: request logging and timing, authentication (with lockout of repeated failures), traffic statistics, rate limiting, upstream circuit breaker, then the route with timeouts and retries.

## The control loop

```mermaid
flowchart LR
  Stats[Per-minute statistics in Redis] --> Scorer[Anomaly scorer]
  Scorer --> Policy[Limit policy]
  Policy --> Limit[gw:limit key]
  Limit --> Bucket[Gateway token bucket]
  Bucket --> Stats
```

Every minute the control plane scores the last completed minute of each recently active client against its own learned baseline (exponentially weighted mean and variance, z-scores, a sustained overload rule). The score is turned into a factor that lowers the client's rate and burst immediately and relaxes them gradually. The gateway applies the override inside the same Redis script that does the rate limiting.

## Failure behavior

| Failure | Behavior |
|---|---|
| Upstream slow or failing | Timeouts, retries for GET only, circuit breaker with fast `503` |
| Redis slow or down | One guard with timeouts and a circuit breaker; known clients authenticate from a cache for 5 minutes; rate limiting falls back to per-instance limits |
| Redis loses data | Reconciliation repairs the API keys; baselines rebuild from traffic |
| Repeated failed authentication | Lockout per address for failing requests only |

## Decisions

The reasoning behind each design choice is in `docs/adr`:

| ADR | Topic |
|---|---|
| 001 | Data plane and control plane split |
| 002 | Gateway authentication |
| 003 | Rate limiting |
| 004 | Traffic statistics |
| 005 | Observability |
| 006 | Anomaly scoring |
| 007 | Adaptive limits |
| 008 | Evaluation methodology |
| 009 | Scoring changes driven by the evaluation |
| 010 | Upstream resilience |
| 011 | Graceful degradation when Redis is down |
| 012 | Security hardening |
| 013 | Key reconciliation |
