# Evaluation results

Simulated 90 minutes of traffic for 45 clients (5 for each of 9 profiles) on a plan of 60 requests per minute with burst 20. Seeds 42 (used for tuning) and 1001 (holdout, never tuned on).

Scorer: alpha 0.1, warm-up 10 minutes, z ramp 2.0 to 6.0, relative deviation floor 0.2, freeze at score 0.5 for at most 30 minutes. Limits: activation 0.2, minimum factor 0.1, recovery 0.1 per minute. Sustained overload: demand of at least 2.0 times the plan for 3 consecutive minutes forces the score to 1.

## Seed 42 (tuning)

### Headline

| Metric | Static limiter | Adaptive limiter |
|---|---|---|
| Attack requests served | 25.3% | 6.2% |
| Legitimate requests rejected | 0.5% | 1.9% |
| Legitimate client-minutes restricted by mistake | n/a | 35 of 2975 (1.2%) |
| Restricted minutes after an attack ended (recovery) | n/a | 75 |

### Attacker profiles

| Profile | Attack requests | Served (static) | Served (adaptive) | Mean detection delay | Clients never detected | Restricted before attack | Restricted after attack |
|---|---|---|---|---|---|---|---|
| burst-attacker | 39839 | 15.3% | 2.4% | 1.0 min | 0 of 5 | 0 | 25 |
| scraper | 11188 | 67.8% | 9.9% | 1.0 min | 0 of 5 | 0 | 25 |
| credential-stuffer | 7988 | 76.1% | 11.8% | 1.0 min | 0 of 5 | 0 | 25 |
| slow-ramp | 53452 | 29.3% | 16.4% | 34.4 min | 0 of 5 | 0 | 0 |
| abusive-from-start | 134855 | 20.1% | 2.7% | 3.0 min | 0 of 5 | 0 | 0 |

### Legitimate profiles

| Profile | Requests | Rejected (static) | Rejected (adaptive) | Clients restricted at least once | Restricted minutes |
|---|---|---|---|---|---|
| steady | 13338 | 0.0% | 0.0% | 0 of 5 | 0 |
| diurnal | 12842 | 0.0% | 0.0% | 0 of 5 | 0 |
| growing | 14302 | 0.0% | 0.0% | 0 of 5 | 0 |
| bursty-legit | 9979 | 3.7% | 10.6% | 5 of 5 | 35 |

### What restricted legitimate clients

| Dominant feature | Restricted by mistake (minutes) | Recovery (minutes) |
|---|---|---|
| none | 20 | 60 |
| overload | 0 | 5 |
| requests | 15 | 10 |

## Seed 1001 (holdout)

### Headline

| Metric | Static limiter | Adaptive limiter |
|---|---|---|
| Attack requests served | 25.4% | 6.3% |
| Legitimate requests rejected | 0.5% | 2.0% |
| Legitimate client-minutes restricted by mistake | n/a | 35 of 2975 (1.2%) |
| Restricted minutes after an attack ended (recovery) | n/a | 75 |

### Attacker profiles

| Profile | Attack requests | Served (static) | Served (adaptive) | Mean detection delay | Clients never detected | Restricted before attack | Restricted after attack |
|---|---|---|---|---|---|---|---|
| burst-attacker | 39691 | 15.4% | 2.4% | 1.0 min | 0 of 5 | 0 | 25 |
| scraper | 11025 | 68.8% | 10.0% | 1.0 min | 0 of 5 | 0 | 25 |
| credential-stuffer | 7924 | 76.8% | 12.0% | 1.0 min | 0 of 5 | 0 | 25 |
| slow-ramp | 53265 | 29.7% | 16.6% | 34.2 min | 0 of 5 | 0 | 0 |
| abusive-from-start | 135048 | 20.1% | 2.7% | 3.0 min | 0 of 5 | 0 | 0 |

### Legitimate profiles

| Profile | Requests | Rejected (static) | Rejected (adaptive) | Clients restricted at least once | Restricted minutes |
|---|---|---|---|---|---|
| steady | 13405 | 0.0% | 0.0% | 0 of 5 | 0 |
| diurnal | 12590 | 0.0% | 0.0% | 0 of 5 | 0 |
| growing | 14401 | 0.0% | 0.0% | 0 of 5 | 0 |
| bursty-legit | 10059 | 3.5% | 10.5% | 5 of 5 | 35 |

### What restricted legitimate clients

| Dominant feature | Restricted by mistake (minutes) | Recovery (minutes) |
|---|---|---|
| none | 20 | 60 |
| overload | 0 | 5 |
| requests | 15 | 10 |

## Definitions

- Attack requests served: share of requests in malicious minutes that reached the upstream.
- Legitimate requests rejected: share of requests in legitimate minutes that received 429.
- Materially restricted: the client's effective limit is at most half of its plan.
- Restricted by mistake: a legitimate minute, before the client's first malicious minute (or for a client that never attacks), in which the client was materially restricted.
- Recovery: legitimate minutes after a client's attack began in which it was still materially restricted.
- Detection delay: minutes from the first malicious minute until the first malicious minute in which the client was materially restricted. 1.0 means the second malicious minute, the earliest possible with per-minute scoring.
- Dominant feature: the feature with the largest weighted contribution to the score that produced the restriction ("none" means the score was below the activation threshold).
- Static limiter: plan limits only. Adaptive limiter: the real scorer and limit policy from the control plane; the token bucket is a Java mirror of the gateway script.
- The traffic is synthetic and demand does not react to limits.
