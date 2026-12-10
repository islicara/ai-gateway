package com.aigateway.gateway.security;

import java.net.InetAddress;

record Cidr(byte[] network, int prefixLength) {

    static Cidr parse(String value) {
        String text = value.trim();
        int slash = text.indexOf('/');
        String addressPart = slash < 0 ? text : text.substring(0, slash).trim();
        InetAddress address = ClientAddressResolver.parseLiteral(addressPart)
                .orElseThrow(() -> new IllegalArgumentException("Invalid address in trusted proxy entry: " + value));
        byte[] bytes = address.getAddress();
        int maxPrefix = bytes.length * 8;
        int prefix = slash < 0 ? maxPrefix : Integer.parseInt(text.substring(slash + 1).trim());
        if (prefix < 0 || prefix > maxPrefix) {
            throw new IllegalArgumentException("Invalid prefix length in trusted proxy entry: " + value);
        }
        return new Cidr(bytes, prefix);
    }

    boolean contains(InetAddress candidate) {
        byte[] bytes = candidate.getAddress();
        if (bytes.length != network.length) {
            return false;
        }
        int fullBytes = prefixLength / 8;
        for (int i = 0; i < fullBytes; i++) {
            if (bytes[i] != network[i]) {
                return false;
            }
        }
        int remainingBits = prefixLength % 8;
        if (remainingBits == 0) {
            return true;
        }
        int mask = (0xFF << (8 - remainingBits)) & 0xFF;
        return (bytes[fullBytes] & mask) == (network[fullBytes] & mask);
    }
}
