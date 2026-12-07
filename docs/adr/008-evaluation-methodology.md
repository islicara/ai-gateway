# ADR 008: Evaluation methodology

## Status
Accepted

## Context
Adaptive limits cost real traffic when they are wrong. Whether they help must be measured, not assumed. A live experiment needs more than 30 minutes per scenario because the scorer needs warm-up, and real traffic has no labels.

## Decision
- A simulator runs in virtual time, one simulated minute per step, deterministically from a seed. It lives in the control plane test sources and runs with the normal test suite.
- It reuses the real scorer, baseline, feature extraction and limit policy. The token bucket is a Java mirror of the Lua script (continuous refill, capacity clamp, one token per request).
- Demand is generated up front and replayed identically through a static limiter (plan limits only) and the adaptive limiter, so the comparison is paired. Demand does not react to limits.
- Nine client profiles, five clients each: four legitimate (steady, diurnal, growing, bursty-legit) and five attackers (burst, scraper, credential stuffer, slow ramp, abusive from the start). Every simulated minute is labeled legitimate or malicious.
- A client is materially restricted in a minute when its effective limit is at most half of the plan.
- Metrics: share of attack requests served, share of legitimate requests rejected, legitimate client-minutes restricted by mistake, restricted minutes after an attack ended (recovery), detection delay per attacker profile, and clients never detected.
- Results are written to a markdown file by the test. The baseline is committed as `docs/evaluation-baseline.md`. Later tuning writes its own file so before and after can be compared.
- CI assertions are sanity bounds, not targets: the adaptive limiter must serve clearly less attack traffic than the static one for the burst, scraping and credential stuffing profiles, and must reject less than 10% of legitimate requests.

## Consequences
- The traffic is synthetic. It shows the model behaves as designed on these patterns, not how it performs on real traffic.
- The Java token bucket could drift from the Lua script. The gateway tests cover the Lua, and a live load test is planned for M10.
- Tuning thresholds against the same seed overfits. Tuning uses seed 42 and is validated on a different holdout seed.
- Attackers here are open-loop: they do not adapt their behavior to the limits.
