# Contributing

Thanks for your interest in AI Gateway.

## Requirements

- Java 21 and Docker (the integration tests start Postgres and Redis with Testcontainers)
- Each module ships its own Maven wrapper (`mvnw`, `mvnw.cmd`)

## Build and test

    mvn -B verify

Run it from the repository root to build and test both modules, or run `./mvnw verify` inside `gateway` or `control-plane`.

## Run it

Everything in containers:

    bash scripts/init-env.sh
    docker compose -f deploy/docker-compose.yml --profile apps up --build -d

Only the infrastructure in containers and the services from your IDE or `mvnw spring-boot:run`:

    docker compose -f deploy/docker-compose.yml up -d

## Layout

| Path | Contents |
|---|---|
| `gateway` | Spring Cloud Gateway: authentication, rate limiting, statistics, resilience |
| `control-plane` | Admin API, anomaly scoring, adaptive limits, key reconciliation, simulator tests |
| `deploy` | Docker Compose, Prometheus and Grafana configuration |
| `docs` | Architecture, ADRs, evaluation reports, load testing |
| `tools`, `loadtest`, `scripts` | Echo backend, k6 script, helper scripts |

## Conventions

- Small commits with conventional prefixes: `feat:`, `fix:`, `test:`, `docs:`, `refactor:`, `ci:`, `chore:`.
- One branch and one pull request per change, squash merged. Please wait for CI to be green.
- The code base avoids code comments. Names carry the meaning, and design decisions are written down as ADRs in `docs/adr`.
- Behavior changes need tests. Changes to scoring or limits need a new evaluation report (see `docs/adr/008-evaluation-methodology.md`).
- Security issues: see `SECURITY.md`.
