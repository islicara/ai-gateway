package com.aigateway.gateway.resilience;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

final class FakeUpstream {

    interface Handler {
        int handle(String method, int call) throws InterruptedException;
    }

    private final HttpServer server;
    private final AtomicInteger calls = new AtomicInteger();
    private volatile Handler handler = (method, call) -> 200;

    FakeUpstream() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable);
            thread.setDaemon(true);
            return thread;
        }));
        server.createContext("/", exchange -> {
            int call = calls.incrementAndGet();
            int status;
            try {
                status = handler.handle(exchange.getRequestMethod(), call);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                status = 500;
            }
            byte[] body = ("status " + status).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    int port() {
        return server.getAddress().getPort();
    }

    int calls() {
        return calls.get();
    }

    void handler(Handler handler) {
        this.handler = handler;
    }

    void reset() {
        calls.set(0);
        handler = (method, call) -> 200;
    }

    void stop() {
        server.stop(0);
    }
}
