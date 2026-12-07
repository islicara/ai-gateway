package com.aigateway.controlplane.scoring;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties({ScoringProperties.class, OverloadProperties.class})
public class ScoringConfiguration {

    @Bean
    AnomalyScorer anomalyScorer(ScoringProperties properties) {
        return new AnomalyScorer(properties);
    }

    @Bean
    OverloadRule overloadRule(OverloadProperties properties) {
        return new OverloadRule(properties);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
