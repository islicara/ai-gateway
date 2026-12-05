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

> Admin endpoints are unauthenticated until M10. Do not expose them.

## Known limitations
- If Redis is unavailable right after a database commit, Redis and Postgres can diverge until a reconciliation job exists.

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
