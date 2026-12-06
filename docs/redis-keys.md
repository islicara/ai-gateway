# Redis key schema

| Key | Type | Written by | Read by | TTL |
|---|---|---|---|---|
| `gw:key:{sha256(apiKey)}` | hash: clientId, plan, rpm, burst | control-plane | gateway | none (deleted on revoke) |
| `gw:limit:{clientId}` | hash: rpm, burst, factor, score, minute, updated_at | control-plane (adaptive limit job) | gateway (token bucket Lua) | 3 min, refreshed on every run (expiry means back to plan limits) |
| `gw:bucket:{clientId}` | hash: tokens, ts | gateway (Lua) | gateway | 2x refill time |
| `gw:stats:{clientId}:{minute}` | hash: req, err4xx, err5xx, limited, latency_ms | gateway (Lua) | control-plane | 1h |
| `gw:paths:{clientId}:{minute}` | HyperLogLog of distinct request paths | gateway (Lua) | control-plane | 1h |
| `gw:active` | sorted set: clientId scored by last seen epoch second | gateway (Lua) | control-plane | entries older than 1h pruned on write |
| `gw:baseline:{clientId}` | hash: obs, frozen, last_minute, last_score, and {feature}_mean and {feature}_var per feature | control-plane | control-plane | 7d, refreshed on write |

`minute` is the Redis server time in seconds divided by 60 (integer division).
