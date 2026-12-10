package com.aigateway.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ClientAddressResolverTest {

    private static MockServerWebExchange exchange(String remote, String... forwardedFor) throws Exception {
        MockServerHttpRequest.BaseBuilder<?> builder = MockServerHttpRequest.get("/api/items");
        builder.remoteAddress(new InetSocketAddress(InetAddress.getByName(remote), 40000));
        for (String value : forwardedFor) {
            builder.header("X-Forwarded-For", value);
        }
        return MockServerWebExchange.from(builder.build());
    }

    @Test
    void withoutTrustedProxiesTheSocketAddressIsUsed() throws Exception {
        ClientAddressResolver resolver = new ClientAddressResolver(List.of());

        assertThat(resolver.resolve(exchange("198.51.100.4", "203.0.113.9"))).isEqualTo("198.51.100.4");
    }

    @Test
    void aTrustedProxyHandsOverTheForwardedClient() throws Exception {
        ClientAddressResolver resolver = new ClientAddressResolver(List.of("10.0.0.0/8"));

        assertThat(resolver.resolve(exchange("10.0.0.5", "203.0.113.7"))).isEqualTo("203.0.113.7");
    }

    @Test
    void spoofedEntriesOnTheLeftAreIgnored() throws Exception {
        ClientAddressResolver resolver = new ClientAddressResolver(List.of("10.0.0.0/8"));

        assertThat(resolver.resolve(exchange("10.0.0.5", "1.2.3.4, 203.0.113.7"))).isEqualTo("203.0.113.7");
    }

    @Test
    void trustedHopsAreSkipped() throws Exception {
        ClientAddressResolver resolver = new ClientAddressResolver(List.of("10.0.0.0/8"));

        assertThat(resolver.resolve(exchange("10.0.0.5", "203.0.113.7, 10.0.0.9"))).isEqualTo("203.0.113.7");
    }

    @Test
    void anUntrustedPeerCannotSetTheForwardedAddress() throws Exception {
        ClientAddressResolver resolver = new ClientAddressResolver(List.of("10.0.0.0/8"));

        assertThat(resolver.resolve(exchange("198.51.100.4", "203.0.113.7"))).isEqualTo("198.51.100.4");
    }

    @Test
    void malformedOrHostNameEntriesFallBackToTheSocketAddress() throws Exception {
        ClientAddressResolver resolver = new ClientAddressResolver(List.of("10.0.0.0/8"));

        assertThat(resolver.resolve(exchange("10.0.0.5", "evil.example.com"))).isEqualTo("10.0.0.5");
        assertThat(resolver.resolve(exchange("10.0.0.5", "999.1.1.1"))).isEqualTo("10.0.0.5");
    }

    @Test
    void supportsIpv6Ranges() throws Exception {
        ClientAddressResolver resolver = new ClientAddressResolver(List.of("fd00::/8"));

        assertThat(resolver.resolve(exchange("fd00::1", "2001:db8::5")))
                .isEqualTo(InetAddress.getByName("2001:db8::5").getHostAddress());
    }

    @Test
    void prefixesThatAreNotOnByteBoundariesAreMatchedBitByBit() throws Exception {
        ClientAddressResolver resolver = new ClientAddressResolver(List.of("192.168.1.0/25"));

        assertThat(resolver.resolve(exchange("192.168.1.100", "203.0.113.7"))).isEqualTo("203.0.113.7");
        assertThat(resolver.resolve(exchange("192.168.1.200", "203.0.113.7"))).isEqualTo("192.168.1.200");
    }
}
