package com.aigateway.controlplane.stats;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class TrafficStatsReader {

    private static final String STATS_PREFIX = "gw:stats:";
    private static final String PATHS_PREFIX = "gw:paths:";

    private final StringRedisTemplate redis;

    public TrafficStatsReader(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public List<MinuteStats> recentMinutes(UUID clientId, int minutes) {
        long currentMinute = Instant.now().getEpochSecond() / 60;
        List<MinuteStats> result = new ArrayList<>();
        for (long minute = currentMinute - minutes + 1; minute <= currentMinute; minute++) {
            result.add(readMinute(clientId, minute));
        }
        return result;
    }

    public MinuteStats readMinute(UUID clientId, long minute) {
        Map<Object, Object> fields = redis.opsForHash().entries(STATS_PREFIX + clientId + ":" + minute);
        long requests = number(fields, "req");
        long latencyTotal = number(fields, "latency_ms");
        Long distinct = redis.opsForHyperLogLog().size(PATHS_PREFIX + clientId + ":" + minute);
        return new MinuteStats(
                minute,
                Instant.ofEpochSecond(minute * 60).toString(),
                requests,
                number(fields, "err4xx"),
                number(fields, "err5xx"),
                number(fields, "limited"),
                requests == 0 ? 0 : latencyTotal / requests,
                distinct == null ? 0 : distinct);
    }

    public long requestCount(UUID clientId, long minute) {
        Object value = redis.opsForHash().get(STATS_PREFIX + clientId + ":" + minute, "req");
        return value == null ? 0 : Long.parseLong(value.toString());
    }
    private static long number(Map<Object, Object> fields, String name) {
        Object value = fields.get(name);
        return value == null ? 0 : Long.parseLong(value.toString());
    }
}
