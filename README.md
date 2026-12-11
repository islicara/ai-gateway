# AI Gateway

API gateway with adaptive, AI-based rate limiting.

Status: work in progress.

## Running locally
    docker compose -f deploy/docker-compose.yml up -d
    cd control-plane
    .\mvnw.cmd spring-boot:run

Host ports: Postgres 5433, Redis 6380 (chosen to avoid clashes with other local services).

## Control plane API (M1)
- `POST   /admin/clients`                  create a client (`{"name": "...", "plan": "free|pro"}`)
- `GET    /admin/clients/{id}`             get a client
- `POST   /admin/clients/{id}/keys`        issue an API key (raw key shown once)
- `DELETE /admin/clients/{id}/keys/{kid}`  revoke a key

> Admin endpoints require a bearer token, see Security below.

## Known limitations
- If Redis is unavailable right after a database commit, Redis and Postgres can diverge until a reconciliation job exists.

## Gateway (M2)
The gateway (port 8090) authenticates requests with an API key and forwards `/api/**` to the configured upstream.

    # dev upstream that echoes what it receives
    java tools/echo-backend/EchoBackend.java
    cd gateway
    .\mvnw.cmd spring-boot:run

- Send `X-API-Key: <key issued by the control plane>`.
- `401` for a missing, unknown or revoked key. `503` if the key lookup (Redis) is unavailable.
- Upstreams receive trusted `X-Client-Id` and `X-Client-Plan` headers; `X-API-Key` is stripped.
- Every response carries `X-Request-Id`.
- Design notes: `docs/adr/002-gateway-authentication.md`.

## Rate limiting (M3)
Each client is limited by a token bucket: capacity is the plan burst, refill is requests per minute divided by 60. State lives in Redis and is updated by an atomic Lua script, so it is shared across gateway instances.

- Over the limit: `429` with `Retry-After` (seconds), `X-RateLimit-Limit` and `X-RateLimit-Remaining`.
- Allowed responses also carry `X-RateLimit-Limit` and `X-RateLimit-Remaining`.
- The limiter fails open: if it errors or exceeds 100 ms, the request is admitted and a warning is logged.
- Design notes: `docs/adr/003-rate-limiting.md`.

Plans: `free` is 60 requests per minute with burst 20, `pro` is 600 per minute with burst 200.

## Traffic statistics (M4)
The gateway records per-client traffic in one-minute buckets in Redis: request count, client errors, server errors, rate-limited requests, total latency, and the number of distinct paths. Recording happens after the response and never delays a request; failures are logged and dropped.

- Inspect a client: `GET /admin/clients/{id}/stats?minutes=5` (1 to 60 minutes, oldest first, empty minutes are zeros).
- Only authenticated requests are recorded.
- Key layout: `docs/redis-keys.md`. Design notes: `docs/adr/004-traffic-statistics.md`.

## Observability (M5)
Both services expose Prometheus metrics at `/actuator/prometheus`. `docker compose up -d` also starts Prometheus (http://localhost:9091) and Grafana (http://localhost:3010, login `admin` / `admin`, local use only) with a provisioned **Gateway overview** dashboard.

Gateway metrics (labels are always from small fixed sets, never client ids or paths):
- `gateway_requests_seconds` (timer and histogram) by `plan` and `status_class`
- `gateway_auth_rejections_total` by `reason`
- `gateway_ratelimit_decisions_total` by `plan` and `result` (`allowed`, `rejected`, `fail_open`)
- `gateway_stats_dropped_total`

Logs are one line per request with `request_id`, `method`, `path`, `status`, `client_id` and `duration_ms`. Run with the `json` profile for structured JSON:

    cd gateway
    .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=json"

Design notes: `docs/adr/005-observability.md`.

## Anomaly scoring (M6)
The control plane learns each client's normal behavior and scores how unusual the latest minute is, from 0 (normal) to 1 (very unusual). It is statistical anomaly detection (no LLM): per-client EWMA baselines, z-scores per feature, and a weighted noisy-OR combination.

- Features per minute: request count, client error ratio, rate-limited ratio, distinct paths.
- Score the last completed minute: `POST /admin/clients/{id}/score` (optional `?minute=<epoch minute>` for a completed past minute). The response explains the score per feature (value, baseline mean, effective deviation, z-score, score).
- The first 10 observed minutes are warm-up (score 0). While a client is anomalous its baseline is frozen, so attacks are not learned as normal.
- Scores do not change limits yet; adaptive limits arrive in M7.
- Tunables are under `scoring:` in the control plane `application.yml`.
- Design notes: `docs/adr/006-anomaly-scoring.md`.

## Adaptive limits (M7)
A scheduled job in the control plane (second 5 of every minute) scores the last completed minute for every client seen in the last 15 minutes and lowers that client's limit when its score is high. The gateway applies the override inside the token bucket script.

- Score up to 0.2 changes nothing; above that the plan limit (rate and burst) shrinks linearly down to 10% at score 1.0.
- Tightening is immediate; relaxing is gradual (plus 0.1 of the plan per scored minute, so nine minutes from the floor), which prevents flapping.
- The override lives at `gw:limit:{clientId}` with a 3 minute expiry. If the control plane stops, limits go back to the plan automatically.
- Overrides can only lower a limit; the gateway uses the smaller of plan and override. `X-RateLimit-Limit` reports the effective limit.
- Inspect a client: `GET /admin/clients/{id}/limit`. Score and apply a completed minute: `POST /admin/clients/{id}/limit/refresh?minute=<epoch minute>`.
- Adjustments are counted in `controlplane_limit_adjustments_total` (label `action`).
- Tunables are under `limits:` in the control plane `application.yml`; set `scheduler.cron=-` to disable the job.
- Design notes: `docs/adr/007-adaptive-limits.md`.

## Evaluation (M8)
A simulator replays synthetic, labeled traffic through a static limiter and through the adaptive limiter (the real scorer and limit policy; the token bucket is a Java mirror of the gateway script). It covers nine client profiles: four legitimate (steady, diurnal, growing, bursty) and five attackers (burst, scraper, credential stuffer, slow ramp, abusive from the start).

- Results of every tuning iteration: `docs/evaluation/` (`1-baseline.md` to `4-sustained-overload.md`).
- Reproduce and regenerate: `cd control-plane; .\mvnw.cmd test "-Dtest=EvaluationTest" "-Devaluation.output=../docs/evaluation/4-sustained-overload.md"`.
- The simulator runs in the normal test suite with loose sanity assertions, so CI catches regressions.
- Methodology and limits: `docs/adr/008-evaluation-methodology.md`.

## Evaluation results (M8b)
The first evaluation found too many false positives, so the scorer was tuned in three steps and each step was re-measured on two seeds (`docs/evaluation/`, ADR 009). Final results against the static limiter (tuning seed 42 / holdout seed 1001):

| Metric | Static limiter | Adaptive limiter |
|---|---|---|
| Attack requests served | 25.3% / 25.4% | 6.2% / 6.3% |
| Legitimate requests rejected | 0.5% / 0.5% | 1.9% / 2.0% |
| Legitimate client-minutes restricted by mistake | n/a | 35 of 2975 (1.2%) / 35 of 2975 (1.2%) |

- The rate-limited ratio no longer feeds the score (the limiter's own rejections kept clients restricted).
- The client error ratio is smoothed for low-volume minutes.
- A sustained overload rule (demand at least twice the plan for 3 minutes) forces the score to 1. It is based on demand, not on rejections, and it catches clients that are abusive from their first minute.
- Known limits: a legitimate spike looks like an attack to a per-client baseline, and slow ramps are only caught at twice the plan rate (about 34 minutes).
- Tunables are under `overload:` and `scoring:` in the control plane `application.yml`.

## Resilience (M9)
The gateway protects itself and its upstream:

- Timeouts per route: connect 1 s, response 5 s (`504` on timeout).
- Retries: only `GET`, at most 2 retries, on 5xx responses and I/O errors. Writes are never repeated automatically.
- Circuit breaker: after at least 10 recent calls with at least 50% failures (5xx or errors) the circuit opens and requests get an immediate `503` with `Retry-After` and error `upstream_unavailable`. After 10 s it lets 3 trial calls through and closes once they succeed. Invalid-key floods and rate-limited requests never reach the breaker.
- Metrics: `gateway_upstream_circuit_state` (0 closed, 1 half-open, 2 open), `gateway_upstream_circuit_rejections_total`, `gateway_upstream_failures_total`; see the **Gateway resilience** dashboard.
- Graceful shutdown on both services. The gateway has `/actuator/health/liveness` and `/actuator/health/readiness` (readiness does not depend on Redis, see M9b).
- Tunables are under `resilience:` in the gateway `application.yml`.
- A parity test runs the real token bucket script and the simulator's Java bucket on identical randomized traffic.
- Design notes: `docs/adr/010-upstream-resilience.md`.

## Redis degradation (M9b)
Every gateway Redis call (key lookup, rate limit script, statistics) goes through one guard: a timeout plus a circuit breaker. While Redis is slow or down:

- Authentication keeps working for clients whose key was verified in the last 5 minutes, from an in-memory cache. Unknown keys get `503` with `auth_unavailable`. Redis is always asked first, and a "key does not exist" answer removes the cache entry, so revocation is immediate while Redis is reachable.
- Rate limiting falls back to a per-instance token bucket with the client's plan limits (`429` with `Retry-After` still works, `X-RateLimit-*` headers are omitted). Adaptive restrictions are not applied until Redis returns.
- Traffic statistics are skipped and counted in `gateway_stats_dropped_total`.
- Readiness no longer depends on Redis, so instances stay in rotation in degraded mode. Redis health is still part of `/actuator/health`.
- Metrics: `gateway_redis_circuit_state`, `gateway_redis_fallbacks_total` (label `component`), and the rate limit decision results `fallback_allowed` and `fallback_rejected`. See the **Gateway resilience** dashboard.
- Tunables are under `resilience.redis` in the gateway configuration (timeouts, guard thresholds, cache size and staleness).
- A chaos test pauses the real Redis container and checks degradation and recovery.
- Trade-offs and limits: `docs/adr/011-redis-degradation.md`.

## Security (M10)
- **Admin API:** every request under `/admin` needs `Authorization: Bearer <token>`. The control plane is configured with SHA-256 hashes of accepted tokens only (`admin.auth.hashes`, comma separated; from the environment: `ADMIN_AUTH_HASHES`). Several hashes can be active at once, so tokens can be rotated without downtime. The service refuses to start with authentication enabled and no hash. Generate a token and its hash:

        $bytes = New-Object byte[] 32
        [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        $adminToken = "adm_" + [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+','-').Replace('/','_')
        $adminHash = ([System.Security.Cryptography.SHA256]::Create().ComputeHash([Text.Encoding]::UTF8.GetBytes($adminToken)) | ForEach-Object { $_.ToString("x2") }) -join ""

- **Management endpoints** (health, probes, Prometheus) are served on separate ports: gateway 8091, control plane 8082. They are not available on the public ports.
- **Lockout:** an address with 20 failed authentications (missing or unknown key) in a minute is locked for 5 minutes; failing requests from it get `429` with `Retry-After`. Valid keys are never affected. Tunables are under `gateway.security` (`failure-limit`, `failure-window`, `lock-duration`, `max-tracked-addresses`).
- **Behind a load balancer**, configure `gateway.security.trusted-proxies` with the proxy ranges (CIDR, comma separated). `X-Forwarded-For` is then read from the right and the first untrusted entry is the client. Without it, the socket address is used and the header is ignored.
- Limits: one shared admin token (no per-user identity), no TLS in these services (terminate it in front), per-instance lockout state. Details: `docs/adr/012-security-hardening.md`.

## Key reconciliation (M10b)
Redis holds a derived copy of the API keys in Postgres. A job (at startup and every 5 minutes, `reconciliation.cron`) compares them and repairs differences: it republishes missing or different keys and removes entries that do not belong to an active key (revoked keys, suspended clients, entries without a database row). `POST /admin/reconcile` runs it on demand and returns a report. At most 1,000 removals per run. Metrics: `controlplane_reconciliation_repairs_total` (label `action`) and `controlplane_reconciliation_runs_total` (label `outcome`); repairs above zero mean a divergence happened. Details and limits: `docs/adr/013-key-reconciliation.md`.

## Load test (M10b)
`loadtest/gateway.js` is a k6 script (steady traffic across 49 clients plus one hot client that should be rate limited). How to run it and how to read the results: `docs/load-testing.md`.
