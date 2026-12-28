# ADR 016: Console packaging

Status: accepted

## Context

ADR 015 planned static console files served by a reverse proxy that also forwards `/admin` to the control plane, so the browser talks to one origin and CORS stays disabled.

## Decision

- The console is built in a Node stage and served by `nginxinc/nginx-unprivileged` (BSD-2-Clause, non-root, listens on 8080 in the container, published on host port 8088).
- nginx forwards `/admin` to `http://control-plane:8081`. The upstream is resolved at request time through Docker's resolver, so nginx starts even if the control plane is still starting.
- Angular routes fall back to `index.html`. Hashed JS and CSS files are cached for a year, `index.html` is not cached by the browser rules of the default configuration.
- Content Security Policy: `default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'`. Scripts are limited to the same origin. Inline styles are allowed because Angular and ECharts set them; a stricter policy is not claimed.
- The image is published as `ghcr.io/islicara/ai-gateway-console` together with the other images.
- The management ports of the services are not proxied.

## Consequences

- The console needs no CORS configuration and no Node on the host.
- The upstream host name `control-plane` is fixed in the nginx configuration; a different deployment layout needs a changed configuration file.
- There is still no TLS: terminate it in front of this proxy.
- The shared admin token is still the only credential (ADR 015).
