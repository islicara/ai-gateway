# ADR 015: Console architecture and authentication MVP

Status: accepted

## Context

The control plane exposes an admin API (ADR 012, ADR 014). Operators need a web console for clients, keys, traffic and anomaly scores. The admin API has one shared bearer token and no CORS.

## Decision

- The console lives in `console/` in this repository and is built with Angular (standalone components, signals, strict TypeScript) and Tailwind CSS.
- In production the console is static files served by a reverse proxy container, which also forwards `/admin` to the control plane. Browser and API share one origin, so CORS stays disabled.
- The TypeScript API client is generated from `/admin/api-docs` and is not edited by hand.
- Authentication MVP: the operator pastes the admin token on a sign-in screen. The token is kept in memory only (a signal), never in localStorage or sessionStorage. A page reload requires signing in again.
- Every request sends `Authorization: Bearer <token>` through one HTTP interceptor. A `401` clears the token and returns to the sign-in screen.
- A strict Content Security Policy is set by the reverse proxy: scripts and styles from the same origin only.
- Dependencies must have permissive licenses (MIT, Apache-2.0, BSD, ISC). Each release lists them in THIRD_PARTY_NOTICES.

## Consequences

- No per-user identity or audit trail until a later login mechanism replaces the shared token.
- Signing in after every reload is accepted for the MVP and is safer than persisting the token.
- The console needs a reverse proxy in the deployment, which is added in a later phase.

## Amendment (C2)

The console generates TypeScript types only (`openapi-typescript`, MIT, run through `npx` and not installed as a dependency, because its peer range does not yet include TypeScript 6) from `console/openapi/admin-api.json`, and a small hand-written `AdminApi` service uses Angular's `HttpClient` with those types. No generated runtime client is kept. Regenerate with `npm run api:generate` after the spec changes.
