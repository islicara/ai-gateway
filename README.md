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
