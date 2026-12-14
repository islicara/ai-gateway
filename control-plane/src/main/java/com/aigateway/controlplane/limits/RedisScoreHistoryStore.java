package com.aigateway.controlplane.limits;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class RedisScoreHistoryStore implements ScoreHistoryStore {

    private static final String KEY_PREFIX = "gw:scorehist:";
    private static final long RETENTION_MINUTES = 180;
    private static final Duration TTL = Duration.ofDays(7);

    private final StringRedisTemplate redis;

    public RedisScoreHistoryStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void record(UUID clientId, ScoreEntry entry) {
        String key = KEY_PREFIX + clientId;
        redis.opsForZSet().removeRangeByScore(key, entry.minute(), entry.minute());
        redis.opsForZSet().add(key, encode(entry), entry.minute());
        redis.opsForZSet().removeRangeByScore(key, Double.NEGATIVE_INFINITY, entry.minute() - RETENTION_MINUTES);
        redis.expire(key, TTL);
    }

    @Override
    public List<ScoreEntry> recent(UUID clientId, long fromMinute, long toMinute) {
        Set<String> members = redis.opsForZSet().rangeByScore(KEY_PREFIX + clientId, fromMinute, toMinute);
        List<ScoreEntry> entries = new ArrayList<>();
        if (members == null) {
            return entries;
        }
        for (String member : members) {
            entries.add(decode(member));
        }
        return entries;
    }

    private static String encode(ScoreEntry entry) {
        return entry.minute() + "|" + entry.score() + "|" + entry.warmingUp() + "|" + entry.frozen() + "|"
                + entry.overloaded() + "|" + entry.factor();
    }

    private static ScoreEntry decode(String member) {
        String[] parts = member.split("\\|");
        return new ScoreEntry(
                Long.parseLong(parts[0]),
                Double.parseDouble(parts[1]),
                Boolean.parseBoolean(parts[2]),
                Boolean.parseBoolean(parts[3]),
                Boolean.parseBoolean(parts[4]),
                Double.parseDouble(parts[5]));
    }
}
