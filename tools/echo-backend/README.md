
## Gateway (M2)
The gateway (port 8090) authenticates requests with an API key and forwards `/api/**` to the configured upstream.

    # dev upstream that echoes what it receives
    java tools/echo-backend/EchoBackend.java
    cd gateway
    .\mvnw.cmd spring-boot:run

- Send `X-API-Key: <key issued by the control plane>`.
- `401` for a missing, unknown or revoked key. `503` if the key lookup (Redis) is unavailable.
- Upstreams receive trusted `X-Client-Id` and `X-Client-Plan` headers; `X-API-Key` is stripped.
- Every response carries `X-Request-Id`.
- Design notes: `docs/adr/002-gateway-authentication.md`.
