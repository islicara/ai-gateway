# ADR 009: Scoring changes driven by the evaluation

## Status
Accepted. Amends ADR 006 (anomaly scoring).

## Context
The first evaluation (ADR 008, `docs/evaluation/1-baseline.md`) showed the adaptive limiter cutting attack traffic served from 25.3% to 14.9%, but restricting legitimate clients by mistake: 197 mistaken client-minutes (6.6%) on the tuning seed and 103 on the holdout, and rejecting 4.2% of legitimate requests against 0.5% for the static limiter. Attributing every restricted minute to the feature behind its score showed that 61% (tuning) and 51% (holdout) of mistaken minutes came from `rate_limited_ratio`, 17% and 16% from `client_error_ratio`, and the rest from the recovery tail and from the bursty-legit profile.

## Decision
1. `rate_limited_ratio` stays computed and visible in the score explanation but has weight 0 in the score. It is the limiter's own output: once a client is restricted its rejections raise the score, which keeps it restricted. A trivial trigger could sustain itself for many minutes.
2. `client_error_ratio` is computed as errors divided by (requests + 20). With few requests in a minute, one or two errors produced extreme ratios; the pseudo-count keeps low-volume noise small while a real stuffing attack (76 errors in 80 requests) stays obvious.
3. Sustained overload rule: if a client's demand (all requests, including rejected ones) is at least 2.0 times its plan's requests per minute for 3 consecutive minutes, its score is forced to 1.0. The rule applies during warm-up and overloaded minutes do not teach the baseline. Demand does not depend on the limit, so the rule cannot feed on itself, and it releases as soon as the client calms down.

## Evidence (tuning seed 42 / holdout seed 1001)

| Iteration | Attack requests served | Legit requests rejected | Mistaken minutes | Recovery minutes |
|---|---|---|---|---|
| Static limiter | 25.3% / 25.4% | 0.5% / 0.5% | n/a | n/a |
| 1 Baseline | 14.9% / 15.7% | 4.2% / 2.4% | 197 / 103 | 113 / 92 |
| 2 Exclude rate-limited ratio | 18.5% / 18.5% | 2.4% / 2.2% | 111 / 81 | 104 / 84 |
| 3 Smooth error ratio | 18.5% / 18.6% | 1.9% / 2.0% | 35 / 35 | 75 / 75 |
| 4 Sustained overload | 6.2% / 6.3% | 1.9% / 2.0% | 35 / 35 | 75 / 75 |

- Iteration 2 lowered false positives, but it also removed the only signal that caught the slow-ramp attacker (served 12.7% to 29.3%, detection lost). The circular signal was both the main cause of false positives and the only slow-ramp detector.
- Iteration 3 removed almost all remaining accidental restrictions: steady, diurnal and growing clients are never restricted and no attacker is restricted before its attack starts.
- Iteration 4 caught the abusive-from-start profile (20.1% to 2.7% served, detected after 3.0 minutes), which no per-client baseline can catch, and brought slow-ramp back to 16.4% served with every client detected, after a mean of 34 minutes. Burst, scraper and credential stuffing detection (1.0 minute) was unaffected by all changes.

## Consequences
- Attack traffic served is about 75% lower than with the static limiter on both seeds. Legitimate rejections cost 1.4 to 1.5 percentage points more than the static limiter (1.9% and 2.0% against 0.5%), coming from the bursty-legit profile and from the first minutes after an attack ends.
- A legitimate spike is still indistinguishable from an attack for a per-client baseline: bursty-legit clients are restricted (10.6% rejected versus 3.7% static). Fixing this is a product decision (temporary exemptions or burst credits), not a threshold.
- Slow ramps are only caught at twice the plan rate, which is where the 34 minute delay comes from. Lowering the multiplier to 1.5 would catch them sooner but would also trigger on the legitimate 90 request spike. A trend-based detector is a separate piece of work.
- Recovery means up to five restricted minutes after an attack ends (the limit climbs 0.1 per minute), nine minutes to full limits.
- After 30 consecutive overloaded minutes the baseline starts learning again (the existing freeze limit), which can taint it with attack values.
- The two seeds share the same profile definitions, so the holdout only checks sensitivity to random noise, not to attack patterns that were not simulated. A holdout with different profiles is still needed.
- Only the free plan was evaluated.
- The `/score` response gains an `overloaded` field.
