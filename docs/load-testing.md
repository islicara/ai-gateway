# Load testing

`loadtest/gateway.js` is a [k6](https://k6.io) script that drives the gateway through authentication, the Redis rate limiter, traffic statistics and the proxy to a trivial upstream (the echo backend), so it measures the gateway's own overhead.

## What it does

- `setup` creates 50 clients on the `pro` plan (600 requests per minute, burst 200) through the admin API and issues a key for each. The clients stay in the database afterwards, so use a development database.
- `warmup` (15 s, 50 requests per second) lets the JVM warm up. Its results are excluded from the thresholds.
- `steady` (60 s, 300 requests per second) spreads requests across 49 clients, about 6 requests per second each, below the plan rate of 10 per second. Almost no request should be limited.
- `hot` (60 s, 50 requests per second) hits a single client. Its plan allows a burst of 200 plus 10 per second, so about 800 of 3,000 requests are served and about 73% should receive `429`.

## Running it

Start Redis, Postgres, the echo backend, the control plane (with `ADMIN_AUTH_HASHES` set) and the gateway, then, with `$adminToken` set in your session:

    docker run --rm `
      -e ADMIN_TOKEN=$adminToken `
      -e GATEWAY_URL=http://host.docker.internal:8090 `
      -e ADMIN_URL=http://host.docker.internal:8081 `
      -v "${PWD}\loadtest:/scripts" `
      grafana/k6 run --summary-export=/scripts/results.json /scripts/gateway.js

Settings: `CLIENTS`, `RATE`, `HOT_RATE` and `DURATION` (for example `-e DURATION=5m`). With a 5 minute run the hot client's sustained overload also triggers the adaptive limiter (see ADR 009), visible on the dashboards as a tighter limit after about 4 minutes.

## What to look at

- `http_req_duration{scenario:steady}`: p95 and p99 against the thresholds (100 ms and 250 ms).
- `dropped_iterations`: any value above zero means k6 or the system could not sustain the requested rate.
- `http_req_failed`: only statuses other than 200 and 429 count as failures.
- `rate_limited_responses{scenario:hot}` against its request count, compared with the expected 73%.
- The Gateway overview and Gateway resilience dashboards in Grafana during the run (circuit states stay closed, no fallbacks).

## Limits of this test

- Everything runs on one machine, including k6, so the generator and the services compete for CPU. Treat results as relative.
- The upstream is trivial, so this does not say anything about real backends.
- All requests share one source address and use valid keys; the lockout is not exercised.
- Docker networking on Windows adds overhead to every request from k6.
