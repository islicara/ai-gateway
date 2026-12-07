# Evaluation results

Simulated 90 minutes of traffic for 45 clients (5 for each of 9 profiles) on a plan of 60 requests per minute with burst 20. Seed 42.

Scorer: alpha 0.1, warm-up 10 minutes, z ramp 2.0 to 6.0, relative deviation floor 0.2, freeze at score 0.5 for at most 30 minutes. Limits: activation 0.2, minimum factor 0.1, recovery 0.1 per minute.

## Headline

| Metric | Static limiter | Adaptive limiter |
|---|---|---|
| Attack requests served | 25.3% | 14.9% |
| Legitimate requests rejected | 0.5% | 4.2% |
| Legitimate client-minutes restricted by mistake | n/a | 197 of 2975 (6.6%) |
| Restricted minutes after an attack ended (recovery) | n/a | 113 |

## Attacker profiles

| Profile | Attack requests | Served (static) | Served (adaptive) | Mean detection delay | Clients never detected | Restricted before attack | Restricted after attack |
|---|---|---|---|---|---|---|---|
| burst-attacker | 39839 | 15.3% | 2.4% | 1.0 min | 0 of 5 | 1 | 34 |
| scraper | 11188 | 67.8% | 9.9% | 1.0 min | 0 of 5 | 14 | 28 |
| credential-stuffer | 7988 | 76.1% | 10.5% | 0.8 min | 0 of 5 | 30 | 51 |
| slow-ramp | 53452 | 29.3% | 12.7% | 22.2 min | 0 of 5 | 0 | 0 |
| abusive-from-start | 134855 | 20.1% | 20.1% | never | 5 of 5 | 0 | 0 |

## Legitimate profiles

| Profile | Requests | Rejected (static) | Rejected (adaptive) | Clients restricted at least once | Restricted minutes |
|---|---|---|---|---|---|
| steady | 13338 | 0.0% | 2.7% | 2 of 5 | 36 |
| diurnal | 12842 | 0.0% | 4.9% | 4 of 5 | 46 |
| growing | 14302 | 0.0% | 3.6% | 1 of 5 | 32 |
| bursty-legit | 9979 | 3.7% | 10.8% | 5 of 5 | 38 |

## Definitions

- Attack requests served: share of requests in malicious minutes that reached the upstream.
- Legitimate requests rejected: share of requests in legitimate minutes that received 429.
- Materially restricted: the client's effective limit is at most half of its plan.
- Restricted by mistake: a legitimate minute, before the client's first malicious minute (or for a client that never attacks), in which the client was materially restricted.
- Recovery: legitimate minutes after a client's attack began in which it was still materially restricted.
- Detection delay: minutes from the first malicious minute until the first malicious minute in which the client was materially restricted. 1.0 means the second malicious minute, the earliest possible with per-minute scoring.
- Static limiter: plan limits only. Adaptive limiter: the real scorer and limit policy from the control plane; the token bucket is a Java mirror of the gateway script.
- The traffic is synthetic and demand does not react to limits.
