# ADR 013: Key reconciliation

## Status
Accepted. Resolves the limitation "Redis and Postgres can diverge if Redis is down right after a database commit" recorded in earlier releases.

## Context
API keys are created and revoked in Postgres, and copied to Redis after the transaction commits so the gateway can authenticate without touching the database. If Redis is unreachable at that moment, if the process stops between commit and publish, or if Redis loses its data, the two stores disagree. A missing key makes a valid client fail authentication. A key that stays in Redis after revocation keeps working, which is a security problem.

## Decision
- Postgres is the source of truth. Redis entries under `gw:key:` are a derived copy that can be rebuilt at any time.
- A reconciliation job runs at startup and every 5 minutes (`reconciliation.cron`). `POST /admin/reconcile` runs it on demand and returns a report.
- Each run, in this order:
  1. Scan Redis for all `gw:key:` entries.
  2. Read all active keys of active clients from Postgres, with their plan limits.
  3. For each active key, compare the Redis entry (client, plan, rate, burst) with the database. Missing or different entries are rewritten, after checking once more that the key is still active.
  4. Remove every Redis entry that does not belong to an active key: revoked keys, keys of suspended clients and entries without any database row. At most 1,000 removals per run (`reconciliation.max-removals-per-run`); the report says when the cap was reached.
- Listing Redis before reading the database guarantees that a key issued while the job runs is never removed: if it is in the Redis snapshot, it was committed before the database read.
- Runs are serialized, and failures are logged and counted without stopping the schedule.
- Metrics: `controlplane.reconciliation.repairs` with label `action` (`republished` or `removed`) and `controlplane.reconciliation.runs` with label `outcome`. Repairs above zero mean a divergence happened and was healed.
- Settings: `reconciliation.enabled`, `reconciliation.remove-orphans`, `reconciliation.max-removals-per-run`, `reconciliation.run-on-startup`.

## Consequences
- A divergence is repaired within 5 minutes, or immediately after a control plane restart or a manual run. The normal issue and revoke paths still act immediately.
- If a revoke races with a reconciliation run, the revoked key can be written back and stays usable until the next run removes it (at most one interval). The re-check before writing makes the window tiny.
- Each run reads all active keys and scans all `gw:key:` entries, which is fine for tens of thousands of keys. Larger installations need an incremental approach.
- Only API keys are reconciled. Scorer baselines, statistics and limits live only in Redis and are rebuilt by the system after a Redis loss (baselines take about 10 minutes of traffic to warm up).
- Redis is not configured for persistence in the development compose file, so a container recreation loses all of that state.
