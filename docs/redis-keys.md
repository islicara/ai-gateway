# Redis key schema

| Key | Type | Written by | Read by | TTL |
|---|---|---|---|---|
| `gw:key:{sha256(apiKey)}` | hash: clientId, plan, rpm, burst | control-plane | gateway | none (deleted on revoke) |
| `gw:limit:{clientId}` | hash: rpm, burst, score, updatedAt | scorer | gateway | 60s (expiry means back to plan default) |
| `gw:bucket:{clientId}` | hash: tokens, ts | gateway (Lua) | gateway | 2x refill time |
| `gw:stats:{clientId}:{epochMinute}` | hash: req, e4xx, e5xx, bytes | gateway | scorer | 1h |
| `gw:paths:{clientId}:{epochMinute}` | HyperLogLog of distinct paths | gateway | scorer | 1h |
