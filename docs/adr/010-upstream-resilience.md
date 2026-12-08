# ADR 010: Upstream resilience

## Status
Accepted

## Context
The gateway forwards every request to an upstream service it does not control. An upstream that is slow or failing must not exhaust the gateway's connections, and a failing upstream should not receive full traffic while it struggles.

## Decision
- Timeouts per route: connect 1 second, response 5 seconds. A response timeout produces `504`.
- Retries: only `GET`, at most 2 retries (so at most 3 attempts), on 5xx responses and I/O or timeout errors. Methods that change state are never retried automatically, because repeating them can duplicate side effects. Setting `resilience.retries=0` removes the retry filter.
- Circuit breaker, one per upstream, implemented in this project instead of adding a library:
  - Count-based window of the last 20 calls. The circuit opens when at least 10 calls were recorded and at least 50% failed. Failures are 5xx responses and errors; 4xx responses are not failures.
  - Open: requests are rejected immediately with `503`, error `upstream_unavailable` and a `Retry-After` header, without calling the upstream.
  - After 10 seconds the circuit lets up to 3 trial calls through (half-open). Three successful trials close it again. One failed trial opens it again.
  - Requests that are cancelled or end in a client-side error release their trial slot without counting for or against the upstream.
- The breaker runs after authentication, traffic statistics and rate limiting, and outside the retry filter. Invalid-key floods cannot open it, abusive clients stay rate limited during an outage, and each client request counts once, regardless of internal retries.
- Metrics: `gateway.upstream.circuit.state` (0 closed, 1 half-open, 2 open), `gateway.upstream.circuit.rejections` and `gateway.upstream.failures`.
- Graceful shutdown (20 seconds) on both services. The gateway exposes liveness and readiness probes; readiness includes Redis so an instance that cannot reach Redis stops receiving traffic, while liveness stays independent of Redis.
- The token bucket script and the simulator's Java bucket are compared on randomized traffic by a parity test that runs the real script in Redis with virtual time.

## Consequences
- Worst-case latency for a failing GET is the response timeout times the number of attempts (3 x 5 seconds by default).
- Circuit state is per gateway instance. Each instance learns about a bad upstream on its own.
- Requests rejected by the open circuit still consumed a rate limit token and appear as 503 in the client's statistics. 5xx responses are not part of the anomaly features, so this does not affect scoring.
- A single breaker covers the single upstream. Separate breakers per route are needed once there are more routes.
- Results of calls that started before the circuit opened and finish after are attributed to the current state. This is a deliberate simplification.
- If the breaker needs slow-call tracking, per-route configuration or event streams, replacing it with Resilience4j is the natural next step.
