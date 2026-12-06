# ADR 006: Anomaly scoring

## Status
Accepted

## Context
Plan limits treat every client with the same plan identically, but a client that suddenly behaves very differently from its own history (a traffic surge, a burst of errors, a crawl across many paths) deserves a lower limit. The scorer must work with little data per client, be explainable, and be cheap to run.

## Decision
- The scorer lives in the control plane (ADR 001) and reads the per-minute statistics from ADR 004. It scores the last completed minute.
- Features per client per minute: request count, client error ratio (4xx without 429), rate-limited ratio, distinct paths. Latency and 5xx are excluded because the backend causes them, not the client.
- Each client has a baseline of exponentially weighted mean and variance per feature (alpha 0.1), stored at `gw:baseline:{clientId}` with a 7 day expiry.
- z = (value - mean) / effective standard deviation, where the effective standard deviation is the largest of the weighted standard deviation, 20% of the mean, and a per-feature absolute floor. Only increases count.
- Per-feature score ramps linearly from 0 at z = 2 to 1 at z = 6. The overall score combines features with weights as a noisy-OR: 1 - product(1 - weight x feature score), so it stays in 0..1 and several moderate anomalies compound.
- Warm-up: the score is 0 until 10 minutes have been observed, but the baseline still learns.
- Contamination guard: while the overall score is at least 0.5 the baseline is frozen, so an attack is not learned as normal. After 30 consecutive frozen minutes learning resumes, so a legitimate level change is eventually accepted.
- Scoring a minute is idempotent: the baseline stores the last scored minute, and scoring the same or an older minute returns the stored result.
- Results are explainable: the response lists, per feature, the value, baseline mean, effective deviation, z-score and score.

## Consequences
- Detection delay is one to two minutes (completed minutes only).
- A client that is abusive from its first minute has an abusive baseline. Plan limits (ADR 003) remain the backstop.
- A slow ramp (a few percent more every minute) can still move the baseline gradually. The effective floor and the freeze rule reduce this but do not remove it.
- Scoring is not atomic: two scorers working on the same client at once could double-count a minute. One scoring process is assumed until a lock is added.
- Thresholds and weights are starting values. M8 evaluates them against labeled synthetic traffic.
- An alternative model (for example an Isolation Forest) can later be added behind a shared interface; it is not extracted until a second implementation exists.
