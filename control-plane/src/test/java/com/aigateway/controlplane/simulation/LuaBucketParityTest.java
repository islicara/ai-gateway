package com.aigateway.controlplane.simulation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class LuaBucketParityTest {

    private record Limit(int rpm, int burst) {}

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    private LettuceConnectionFactory factory;
    private StringRedisTemplate template;
    private DefaultRedisScript<String> script;

    @BeforeEach
    void connect() throws IOException {
        factory = new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        factory.afterPropertiesSet();
        template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();

        String source = Files.readString(Path.of("../gateway/src/main/resources/scripts/token_bucket.lua"));
        assertThat(source).contains("redis.call('TIME')");
        script = new DefaultRedisScript<>(source.replace("redis.call('TIME')", "{ARGV[4], ARGV[5]}"), String.class);
    }

    @AfterEach
    void disconnect() {
        factory.destroy();
    }

    @Test
    void javaBucketMatchesTheGatewayScriptOnRandomizedTraffic() {
        List<Limit> limits = List.of(new Limit(7, 5), new Limit(13, 1), new Limit(41, 20),
                new Limit(97, 50), new Limit(233, 3));
        Random random = new Random(2026);
        TokenBucket bucket = new TokenBucket();
        String id = UUID.randomUUID().toString();
        long nowMillis = 1000;
        Limit limit = limits.get(0);

        for (int step = 0; step < 5000; step++) {
            if (step % 250 == 0) {
                limit = limits.get(random.nextInt(limits.size()));
            }
            nowMillis += random.nextInt(4) == 0 ? 0 : random.nextInt(700);

            boolean expected = bucket.tryAcquire(nowMillis / 1000.0, limit.rpm(), limit.burst());
            boolean actual = script(id, nowMillis, limit.rpm(), limit.burst()).startsWith("1,");

            assertThat(actual).as("step %d at %d ms with %s", step, nowMillis, limit).isEqualTo(expected);
        }
    }

    @Test
    void javaBucketMatchesTheScriptWhenAnOverrideLowersThePlanLimit() {
        Random random = new Random(7);
        TokenBucket bucket = new TokenBucket();
        String id = UUID.randomUUID().toString();
        template.opsForHash().putAll("gw:limit:" + id, Map.of("rpm", "20", "burst", "4"));
        long nowMillis = 1000;

        for (int step = 0; step < 3000; step++) {
            nowMillis += random.nextInt(5) == 0 ? 0 : random.nextInt(900);

            boolean expected = bucket.tryAcquire(nowMillis / 1000.0, 20, 4);
            boolean actual = script(id, nowMillis, 600, 200).startsWith("1,");

            assertThat(actual).as("step %d at %d ms", step, nowMillis).isEqualTo(expected);
        }
    }

    private String script(String id, long nowMillis, int rpm, int burst) {
        return template.execute(script,
                List.of("gw:bucket:" + id, "gw:limit:" + id),
                String.valueOf(burst), String.valueOf(rpm), "1",
                String.valueOf(nowMillis / 1000), String.valueOf((nowMillis % 1000) * 1000));
    }
}
