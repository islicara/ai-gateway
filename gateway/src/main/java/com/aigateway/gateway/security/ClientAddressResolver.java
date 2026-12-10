package com.aigateway.gateway.security;

import org.springframework.web.server.ServerWebExchange;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ClientAddressResolver {

    private static final String FORWARDED_FOR = "X-Forwarded-For";
    private static final Pattern IPV4 = Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");
    private static final Pattern IPV6 = Pattern.compile("^[0-9a-fA-F:.]+$");

    private final List<Cidr> trustedProxies;

    public ClientAddressResolver(List<String> trustedProxies) {
        this.trustedProxies = trustedProxies.stream().map(Cidr::parse).toList();
    }

    public String resolve(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        InetAddress remoteAddress = remote == null ? null : remote.getAddress();
        if (remoteAddress == null) {
            return "unknown";
        }
        String socketAddress = remoteAddress.getHostAddress();
        if (trustedProxies.isEmpty() || !isTrusted(remoteAddress)) {
            return socketAddress;
        }

        List<String> hops = new ArrayList<>();
        for (String header : exchange.getRequest().getHeaders().getOrEmpty(FORWARDED_FOR)) {
            for (String part : header.split(",")) {
                hops.add(part.trim());
            }
        }
        for (int i = hops.size() - 1; i >= 0; i--) {
            Optional<InetAddress> hop = parseLiteral(hops.get(i));
            if (hop.isEmpty()) {
                return socketAddress;
            }
            if (!isTrusted(hop.get())) {
                return hop.get().getHostAddress();
            }
        }
        return socketAddress;
    }

    private boolean isTrusted(InetAddress address) {
        for (Cidr cidr : trustedProxies) {
            if (cidr.contains(address)) {
                return true;
            }
        }
        return false;
    }

    static Optional<InetAddress> parseLiteral(String value) {
        if (value == null || value.isEmpty()) {
            return Optional.empty();
        }
        try {
            Matcher ipv4 = IPV4.matcher(value);
            if (ipv4.matches()) {
                for (int i = 1; i <= 4; i++) {
                    if (Integer.parseInt(ipv4.group(i)) > 255) {
                        return Optional.empty();
                    }
                }
                return Optional.of(InetAddress.getByName(value));
            }
            if (value.indexOf(':') >= 0 && IPV6.matcher(value).matches()) {
                return Optional.of(InetAddress.getByName(value));
            }
            return Optional.empty();
        } catch (UnknownHostException e) {
            return Optional.empty();
        }
    }
}
