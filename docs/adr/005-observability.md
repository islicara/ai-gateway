# ADR 005: Observability

## Status
Accepted

## Context
Operating the gateway needs answers to: how much traffic, how fast, how many errors, who is being rejected and why, and is the rate limiter healthy. ADR 003 promised visibility into limiter fail-open events.

## Decision
- Metrics use Micrometer and are exposed at `/actuator/prometheus` on both services. Prometheus scrapes them every 5 seconds.
- Gateway metrics:
  - `gateway.requests` timer with tags `plan` and `status_class`, published as a histogram so percentiles can be computed across instances.
  - `gateway.auth.rejections` counter with tag `reason` (missing_api_key, invalid_api_key, auth_unavailable).
  - `gateway.ratelimit.decisions` counter with tags `plan` and `result` (allowed, rejected, fail_open).
  - `gateway.stats.dropped` counter for traffic statistics records that could not be written.
- Cardinality rule: labels must come from small fixed sets. Client ids, API keys and paths are never metric labels. Per-client detail stays in the Redis statistics (ADR 004).
- The request timer is recorded in the outermost filter, so it covers authentication failures and rate-limited requests too. Requests that match no route never reach gateway filters and are not counted.
- Logging: one line per request with request_id, method, path, status, client_id and duration_ms. The `json` profile switches the console to structured JSON, where those fields become top-level members. Warnings and errors include the request id. The `X-Request-Id` header is returned to the caller and forwarded upstream.
- A local Prometheus and Grafana run in docker-compose. Grafana is provisioned with the Prometheus data source and a Gateway overview dashboard.

## Consequences
- A limiter that fails open is visible as `gateway_ratelimit_decisions_total{result="fail_open"}`. The dashboard shows it in red when it is above zero. Alert rules arrive with a deployed environment.
- `/actuator/prometheus` is served on the application port without authentication. Acceptable locally; M10 moves management endpoints to their own port and protects them.
- Grafana runs with the default admin credentials in the local compose file. Local use only.
