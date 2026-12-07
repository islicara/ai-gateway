package com.aigateway.controlplane.simulation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DemandGeneratorTest {

    private static List<ClientDemand> plan(long seed) {
        return DemandGenerator.plan(Profiles.standard(), 2, 90, seed);
    }

    @Test
    void sameSeedGivesIdenticalDemand() {
        assertThat(plan(42)).isEqualTo(plan(42));
    }

    @Test
    void differentSeedsGiveDifferentDemand() {
        assertThat(plan(42)).isNotEqualTo(plan(43));
    }

    @Test
    void labelsTheMinuteWhereEachAttackStarts() {
        List<ClientDemand> demand = plan(42);

        assertThat(find(demand, "steady").firstMalicious()).isEqualTo(-1);
        assertThat(find(demand, "burst-attacker").firstMalicious()).isEqualTo(45);
        assertThat(find(demand, "slow-ramp").firstMalicious()).isEqualTo(30);
        assertThat(find(demand, "abusive-from-start").firstMalicious()).isEqualTo(0);
        assertThat(find(demand, "steady").attacker()).isFalse();
        assertThat(find(demand, "scraper").attacker()).isTrue();
    }

    @Test
    void requestTimesAreSortedAndWithinTheMinute() {
        for (ClientDemand client : plan(42)) {
            for (MinuteDemand minute : client.minutes()) {
                double previous = 0;
                for (Request request : minute.requests()) {
                    assertThat(request.second()).isBetween(0.0, 60.0);
                    assertThat(request.second()).isGreaterThanOrEqualTo(previous);
                    previous = request.second();
                }
            }
        }
    }

    @Test
    void scraperRequestsAreAllDistinctPathsDuringTheAttack() {
        MinuteDemand attackMinute = find(plan(42), "scraper").minutes().get(50);

        assertThat(attackMinute.malicious()).isTrue();
        assertThat(attackMinute.requests()).isNotEmpty();
        assertThat(attackMinute.distinctPaths()).isEqualTo(attackMinute.requests().size());
    }

    private static ClientDemand find(List<ClientDemand> demand, String profile) {
        return demand.stream().filter(client -> client.profile().equals(profile)).findFirst().orElseThrow();
    }
}
