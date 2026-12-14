# Admin API reference

All endpoints are under `/admin` and need `Authorization: Bearer <admin token>` (see ADR 012). Responses are JSON. Errors use the standard Spring error body with the HTTP status. The machine-readable description is served at `GET /admin/api-docs` (OpenAPI, same token).

Secrets are never returned except once: the raw API key appears only in the response that issues it. Hashes are never returned.

| Method and path | Purpose |
|---|---|
| `GET /admin/overview` | Counts of clients (total, active, suspended), keys of active clients, clients seen recently by the gateway, and up to 20 restricted clients with their factors |
| `GET /admin/plans` | Plans with their rate per minute and burst |
| `GET /admin/clients?query=&page=&size=` | Clients, newest first. `query` is a case-insensitive name search, `size` is 1 to 100 |
| `POST /admin/clients` | Create a client: `{"name": "...", "plan": "free\|pro"}` |
| `GET /admin/clients/{id}` | One client |
| `POST /admin/clients/{id}/suspend` | Suspend the client and remove its keys from Redis |
| `POST /admin/clients/{id}/activate` | Activate the client and publish its keys again |
| `GET /admin/clients/{id}/keys` | Key id, prefix, creation and revocation time |
| `POST /admin/clients/{id}/keys` | Issue a key. The raw key is shown once |
| `DELETE /admin/clients/{id}/keys/{keyId}` | Revoke a key |
| `GET /admin/clients/{id}/stats?minutes=` | Per-minute traffic statistics (1 to 60 minutes) |
| `POST /admin/clients/{id}/score?minute=` | Score a completed minute and return the explanation per feature |
| `GET /admin/clients/{id}/score-history?minutes=` | Score, flags and limit factor per scored minute (1 to 180 minutes) |
| `GET /admin/clients/{id}/limit` | Plan limits and effective limits |
| `POST /admin/clients/{id}/limit/refresh?minute=` | Score a completed minute and apply the limit |
| `POST /admin/reconcile` | Repair Redis from the database and return a report |
| `GET /admin/api-docs` | OpenAPI document |

Score history contains the minutes scored by the scheduled job or by `limit/refresh`. The plain `score` endpoint does not record history.

To fetch the OpenAPI document (for example to generate a TypeScript client):

    curl http://localhost:8081/admin/api-docs -H "Authorization: Bearer $ADMIN_TOKEN" -o openapi.json
