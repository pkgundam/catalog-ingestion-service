# 05 — API Surface

## Style

REST over HTTP/JSON. Multipart for file uploads. Async work returns `202 Accepted` with a job id; callers poll the corresponding `GET` endpoint.

## Authentication

**None** in this milestone (POC). All endpoints are open. The Azure milestone introduces ingress-level auth or shared-secret headers; do **not** sprinkle auth checks into controllers now.

## Versioning

No URL versioning for v1. Endpoint paths match PRD-01 verbatim. If a breaking change is needed mid-milestone, introduce `/v2/` prefix; do not silently change schemas.

## Endpoints

All requests/responses are JSON unless noted. Every response includes `X-Correlation-Id`.

### Suppliers

- `POST /suppliers` — Create supplier. Body: `{ code, name }`. Returns `201` with full record.
- `GET /suppliers` — List suppliers. Supports `?active=true` filter. Returns array.

### Mappings

- `POST /mappings` — Create mapping + version 1. Body: `{ supplierId, name, spec }`. Returns mapping with active version.
- `GET /mappings` — List mappings. Supports `?supplierId=…` filter.
- `GET /mappings/{id}` — Get mapping with all versions.
- `PUT /mappings/{id}` — Add a new version. Body: `{ spec, makeActive: bool }`. Returns mapping with version list.
- `POST /mappings/{id}/preview` — Apply active version to sample rows synchronously. Body: `{ rows: [ {…raw…} ] }`. Returns `{ products: [...], errors: [...] }`.

### Ingestions

- `POST /ingestions` — Multipart: `file` (CSV), `supplierId` (form field), `mappingId` (form field). Returns `202 { id, status }`.
- `GET /ingestions/{id}` — Returns job + counts + status.
- `GET /ingestions/{id}/errors` — Paginated validation errors. Query: `?page=0&size=50`.
- `POST /ingestions/{id}/retry` — Re-runs ingestion against the same file + active mapping version. Returns `202`. Allowed only for `FAILED` / `STALE` / `COMPLETED_WITH_ERRORS` jobs.

### Products

- `POST /products/search` — Body: `{ supplierId?, categoryId?, query?, page, size }`. Returns paginated results.
- `GET /products/{productId}` — Returns single product or 404.

### Catalog publish

- `POST /catalog/publish` — Body: `{ simulate?: "timeout" }`. Returns `202 { jobId, status }`.
- `GET /catalog/publish/{jobId}` — Returns publish job + counts + status.

### Health & operations

- `GET /health` — Liveness, always 200 if process is up.
- `GET /actuator/health` — Spring Boot Actuator; reports DB, disk, etc.
- `GET /actuator/info` — Build info (commit SHA, version).
- `GET /actuator/metrics`, `/actuator/prometheus` — metrics surface.

## Error envelope

All non-2xx responses (except 404 fallthrough) return:

```json
{
  "errorCode": "PRICE_PARSE_FAILED",
  "message": "Could not parse 'abc' as a price",
  "correlationId": "ing-20260516-0001",
  "fieldErrors": [
    { "field": "spec.rules[3].transform", "message": "Unknown transform 'foo'" }
  ]
}
```

`fieldErrors` is present only when bean validation produced field-level errors.

## Controlled failure flags

For demo convenience, `POST /ingestions` accepts an optional `simulate` form field (`unsupportedFormat`, `bogusMappingVersion`, `publishTimeout`) to force the corresponding controlled failure even when the CSV is well-formed. Default is none. Documented in README.
