# API Design Note — Reliable Book-a-Cabin

## 1. Resource model

- **Cabin** (existing): `1 ── * Booking`
- **Booking** (existing fields, unchanged): `id`, `cabinId`, `checkIn`, `checkOut`, `guests`, `guestName`, `phone`
- **Idempotency record**: `key → request fingerprint + completed response (status, Location, body)`
- **Booking history event** (append-only): `eventId`, `bookingId`, `eventType (CREATED | UPDATED | DELETED)`, `occurredAt`, full booking snapshot, optional pricing snapshot

Bookings remain readable at the existing canonical URI `/api/bookings/{id}`. Creating a booking is expressed as creating a booking **within a cabin**.

## 2. New endpoint

### `POST /api/cabins/{cabinId}/bookings`

Creates a booking for an existing cabin. The cabin is identified by the path, not the body, so path and body cannot disagree.

**Required header**

- `Idempotency-Key: <opaque client-generated string>` — required, non-blank, max 128 chars. Clients should use a fresh UUID per logical booking attempt.

**Request body — `CreateBookingRequest`** (new DTO)

```json
{
  "checkIn": "2027-01-08",
  "checkOut": "2027-01-11",
  "guests": 5,
  "guestName": "Nana Asante",
  "phone": "0277001122"
}
```

Validation rules:

- `checkIn`, `checkOut`: `@NotNull`
- `guests`: `@NotNull @Min(1)` (use `Integer`, so an omitted value is reported as a field error)
- `guestName`, `phone`: `@NotBlank`
- `checkOut` must be strictly after `checkIn` → `400`, `fields.checkOut`
- `guests` must not exceed the cabin's `sleeps` → `400`, `fields.guests`
- Dates are half-open `[checkIn, checkOut)`: two stays overlap iff `a.checkIn < b.checkOut && b.checkIn < a.checkOut`. Back-to-back stays (checkout day = next check-in) are allowed.
- Past dates are not rejected (the front desk may backfill; avoids date-dependent behavior).

**Responses**

| Status | When | Body / headers |
| --- | --- | --- |
| `201 Created` | Booking created — or an idempotent replay of a successful create | `Location: {base}/api/bookings/{id}`; body is the existing `BookingResponse` (identical to `GET /api/bookings/{id}`) |
| `400 Bad Request` | Bean Validation failure, malformed JSON/date, missing/blank `Idempotency-Key`, `checkOut <= checkIn`, `guests > cabin.sleeps` | `ApiError` with `fields` populated |
| `404 Not Found` | No cabin with `cabinId` | `ApiError`, `fields: {}` |
| `409 Conflict` | Dates overlap an existing booking for that cabin | `ApiError`, `fields: {}`, message naming the conflict |
| `409 Conflict` | `Idempotency-Key` was already used with a different request fingerprint | `ApiError`, `fields: {}` |

All error responses use the existing `ApiError` shape: `{ timestamp, status, error, message, fields }`. No new error envelope, and entities never cross the controller boundary.

## 3. Retry behaviour — exact contract

Idempotency is scoped to this endpoint and keyed by the `Idempotency-Key` value. The fingerprint covers `cabinId` (from the path) plus the normalized request fields.

| Scenario | Result |
| --- | --- |
| First request with key `K` succeeds | One booking created; `201`, `Location`, body; one `CREATED` history event; key `K` stores fingerprint + completed response |
| Retry with same key `K`, same path and same payload, after success | **Replays the stored original response**: same `201`, same `Location`, same booking `id` and body. No new booking, no new history event, booking count unchanged |
| Same key `K`, different payload or different `cabinId` | `409 Conflict` — key already used for a different request; no booking |
| Two concurrent identical requests with key `K` | Service serializes them: first creates and completes; second observes the completed record and replays the same `201` + `Location` + body. Exactly one booking |
| Different key `K2`, same payload, overlapping dates | `409 Conflict` (overlap). `K2` is a distinct attempt |
| Different key `K2`, same payload, non-overlapping dates | Succeeds normally (`201`) |
| First request fails with `400`, `404`, or `409` | No booking and no history event. The key reservation is released, so the same key can be retried and re-evaluated. This avoids caching state-dependent failures (e.g. an overlap that is later cancelled) |
| Missing or blank `Idempotency-Key` | `400 Bad Request`, field-level detail for the header; no booking |
| Booking creation throws before saving | Key reservation is released; no partial booking or history |

### Why this mechanism

The client cannot safely generate or know a server ID before the first response arrives, and reusing an ID or matching natural fields is ambiguous. An explicit client-supplied `Idempotency-Key` is the standard, unambiguous way to correlate retries with the original logical create. Replaying the original `201` + `Location` means the client has one behaviour to code for whether it received the first response or a replay.

### Concurrency placement

Fingerprint check, overlap check, booking save, history append, and completion of the idempotency record happen in one atomic critical section **in the service layer** (per-key serialization plus per-cabin serialization so two different keys cannot both pass a check-then-insert race). The controller only validates and maps HTTP.

### Documented limitation

The current app is in-memory; idempotency records, bookings, and history are lost on restart and are not shared across instances. Keys live for the process lifetime. A database-backed deployment would persist these records with a unique key constraint and a transaction — the contract would not change.

## 4. Booking history

- Append-only store, separate from mutable booking state.
- Existing `POST/PUT/DELETE /api/bookings` behaviour and responses remain exactly as they are, but those service mutations also append history events (full snapshot before/after as appropriate), so front-desk changes are reconstructable too.
- Existing `DELETE /api/bookings/{id}` remains a hard delete from the booking store, so `GET` still returns 404 as today; history survives.

## 5. Seasonal pricing seam

Booking creation/update resolves price through a `BookingPricing` service abstraction returning a per-night breakdown for `[checkIn, checkOut)`. Today it uses `cabin.nightlyRate × nights`; the resulting immutable price snapshot is recorded with the booking/history. Seasonal pricing later replaces only the pricing implementation — the endpoint, request/response DTOs, overlap logic, and idempotency flow stay unchanged.

## 6. Existing endpoints — unchanged

`GET/POST/PUT/DELETE /api/cabins`, `GET /api/bookings`, `GET/POST/PUT/DELETE /api/bookings/{id}` keep their current URIs, payloads, status codes, and validation behaviour. In particular, legacy `POST /api/bookings` remains a front-desk endpoint without overlap/idempotency rules.

## 7. One improvement beyond the brief (implemented)

`GET /api/cabins/{cabinId}/quote?from=YYYY-MM-DD&to=YYYY-MM-DD`

Returns a price quote without creating a booking:

```json
{
  "cabinId": 3,
  "from": "2027-01-08",
  "to": "2027-01-11",
  "nights": 3,
  "total": 3600.00,
  "nightlyRates": [
    { "date": "2027-01-08", "rate": 1200.00 },
    { "date": "2027-01-09", "rate": 1200.00 },
    { "date": "2027-01-10", "rate": 1200.00 }
  ]
}
```

- `200 OK` when the quote is calculated; `400 Bad Request` with field detail for missing/invalid `from`/`to` or `to <= from`; `404 Not Found` for an unknown cabin.
- Uses the same `BookingPricing` abstraction as booking creation, so seasonal pricing will flow through here automatically.
- Value: guests and the front desk can see the full cost and nightly breakdown before committing, reducing surprises and abandoned bookings; it also makes the seasonal-pricing seam visible to clients without a booking being created.

## 8. OpenAPI

Add the new operation with: required `Idempotency-Key` header, request schema and validation constraints, `201` with `Location` header and `BookingResponse`, and `400`/`404`/`409` responses all referencing `ApiError` (including its `fields` map). Existing operations remain documented as they are.
