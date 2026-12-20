# API Design Note — Reliable Book-a-Cabin

## 1. Resource model

- **Cabin** (existing): `1 ── * Booking`
- **Booking** (existing fields, unchanged): `id`, `cabinId`, `checkIn`, `checkOut`, `guests`, `guestName`, `phone`
- **Idempotency record**: `key → request fingerprint + booking snapshot` (status `201` and the `Location` path are reconstructed from the stored booking)
- **Booking history event** (append-only): `eventId`, `bookingId`, `eventType (CREATED | UPDATED | DELETED)`, `occurredAt`, full booking snapshot, optional pricing snapshot

Bookings remain readable at the existing canonical URI `/api/bookings/{id}`. Creating a booking is expressed as creating a booking **within a cabin**. Booking history is readable at `/api/bookings/{id}/history`.

## 2. New endpoints

### `POST /api/cabins/{cabinId}/bookings`

Creates a booking for an existing cabin. The cabin is identified by the path, not the body, so path and body cannot disagree.

**Required header**

- `Idempotency-Key: <UUID>` — required and must be a **canonical UUID**: `xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx` (8-4-4-4-12 hex digits). It is case-insensitive and normalized to lower case, so `ABCDEF...` and `abcdef...` are the same key. Missing, blank, or non-UUID values return `400` with `fields["Idempotency-Key"]`. Clients should generate a fresh UUID per logical booking attempt.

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
- A stay may cover **at most 90 nights** (`BookingPricing.MAX_STAY_NIGHTS`) → `400`, `fields.checkOut`
- `guests` must not exceed the cabin's `sleeps` → `400`, `fields.guests`
- Dates are half-open `[checkIn, checkOut)`: two stays overlap iff `a.checkIn < b.checkOut && b.checkIn < a.checkOut`. Back-to-back stays (checkout day = next check-in, in either direction) are allowed.
- Past dates are not rejected (the front desk may backfill; avoids date-dependent behavior).

**Responses**

| Status | When | Body / headers |
| --- | --- | --- |
| `201 Created` | Booking created — or an idempotent replay of a successful create | `Location: {base}/api/bookings/{id}`; body is the existing `BookingResponse` (identical to `GET /api/bookings/{id}`) |
| `400 Bad Request` | Bean Validation failure, malformed JSON or wrong JSON field type, missing/blank/non-UUID `Idempotency-Key`, `checkOut <= checkIn`, stay longer than 90 nights, `guests > cabin.sleeps` | `ApiError` with `fields` populated |
| `404 Not Found` | No cabin with `cabinId` | `ApiError`, `fields: {}` |
| `405 Method Not Allowed` | Wrong HTTP method for the path | `ApiError`, `fields: {}`, `Allow` header |
| `409 Conflict` | Dates overlap an existing booking for that cabin | `ApiError`, `fields: {}`, message naming the conflict |
| `409 Conflict` | `Idempotency-Key` was already used with a different request fingerprint | `ApiError`, `fields: {}` |
| `409 Conflict` | The booking created by that `Idempotency-Key` has since been deleted | `ApiError`, `fields: {}` |
| `415 Unsupported Media Type` | Request body is not `application/json` | `ApiError`, `fields: {}` |

**All** error responses use the existing `ApiError` shape: `{ timestamp, status, error, message, fields }`, including framework-generated errors (`405`, `415`, `406`, and `404` for an unknown route). No new error envelope, and entities never cross the controller boundary.

### `GET /api/bookings/{id}/history` (new read surface for the history requirement)

Returns the append-only history events for a booking in append order, each with its full booking snapshot and pricing snapshot:

```json
[
  {
    "eventId": 1,
    "bookingId": 3,
    "type": "CREATED",
    "occurredAt": "2026-12-20T12:00:00Z",
    "booking": { "id": 3, "cabinId": 3, "checkIn": "2027-01-08", "...": "..." },
    "priceQuote": {
      "cabinId": 3, "from": "2027-01-08", "to": "2027-01-11",
      "nights": 3, "total": 3600.00,
      "nightlyRates": [ { "date": "2027-01-08", "rate": 1200.00 } ]
    }
  }
]
```

- `200 OK` with the events, or `[]` if the booking exists but has no events.
- `404 Not Found` when the id has neither a booking nor any history.
- History survives a hard delete of the booking, so a cancelled stay can still be reconstructed. The two seeded bookings have a `CREATED` event recorded at startup.
- `400` for a non-numeric id, `405` for a wrong method (all as `ApiError`).

## 3. Retry behaviour — exact contract

Idempotency is scoped to this endpoint and keyed by the normalized `Idempotency-Key` value. The fingerprint covers `cabinId` (from the path) plus the request fields **exactly as supplied** (`checkIn`, `checkOut`, `guests`, `guestName`, `phone`). There is no trimming or other normalization: `"Nana Asante"` and `"Nana Asante "` are different requests and produce `409` when the same key is reused.

| Scenario | Result |
| --- | --- |
| First request with key `K` succeeds | One booking created; `201`, `Location`, body; one `CREATED` history event with pricing snapshot; key `K` stores fingerprint + booking snapshot |
| Retry with same key `K`, same path and same payload, after success | **Replays the stored original response**: same `201`, same booking `id` and body, `Location` path `/api/bookings/{id}`. No new booking, no new history event, booking count unchanged |
| Retry with same key `K` after the booking was deleted through the front desk | `409 Conflict` — the booking created by this key no longer exists; no ghost `201` pointing at a `404` |
| Retry with same key `K` after the booking was updated through the front desk | Replays the stored original booking snapshot; it does not re-run checks or return the updated state |
| Same key `K`, different payload or different `cabinId` | `409 Conflict` — key already used for a different request; no booking |
| Two concurrent identical requests with key `K` | Service serializes them: first creates and completes; second observes the completed record and replays the same `201` + body. Exactly one booking |
| Two concurrent requests with different keys `K1`, `K2` for the same cabin and overlapping dates | Service serializes per cabin: one succeeds with `201`; the other sees the overlap and gets `409 Conflict`. Exactly one booking |
| Different key `K2`, same payload, non-overlapping dates | Succeeds normally (`201`) |
| First request fails with `400`, `404`, or `409` | No booking, no history event, and **no idempotency record is stored**. Nothing needs releasing: there is no reservation step. The same key can be retried and re-evaluated. This avoids caching state-dependent failures (e.g. an overlap that is later cancelled) |
| Missing, blank, or non-UUID `Idempotency-Key` | `400 Bad Request`, field-level detail for the header; no booking |
| Failure after the booking is saved but before history/idempotency completes | Both the booking and idempotency record are rolled back (and price is computed before any write), so a retry with the same key starts clean instead of hitting a phantom overlap |

### Why this mechanism

The client cannot safely generate or know a server ID before the first response arrives, and reusing an ID or matching natural fields is ambiguous. An explicit client-supplied `Idempotency-Key` is the standard, unambiguous way to correlate retries with the original logical create. Requiring a UUID prevents accidental key collisions from short human-readable strings and matches the OpenAPI schema (`format: uuid`). Replaying the original `201` + body means the client has one behaviour to code for whether it received the first response or a replay.

### Concurrency placement

Fingerprint check, overlap check, pricing, booking save, idempotency completion, and history append happen in one critical section **in the service layer** (per-key serialization plus per-cabin serialization so two different keys cannot both pass a check-then-insert race). Locks are fixed-size stripes, so memory does not grow with the number of keys or cabins ever seen. The controller only validates and maps HTTP.

The critical section is mutually exclusive and failure-atomic: the price quote is computed before any write, and if saving the idempotency record or appending history throws, the booking and idempotency record are removed before the exception propagates.

### Documented limitation

The current app is in-memory; idempotency records, bookings, and history are lost on restart and are not shared across instances. Keys live for the process lifetime. A database-backed deployment would persist these records with a unique key constraint and a transaction — the contract would not change.

## 4. Booking history

- Append-only store, separate from mutable booking state.
- Readable through `GET /api/bookings/{id}/history`, including after a hard delete of the booking.
- Existing `POST/PUT/DELETE /api/bookings` behaviour and responses remain exactly as they are, but those service mutations also append history events (full snapshot before/after as appropriate), so front-desk changes are reconstructable too.
- Existing `DELETE /api/bookings/{id}` remains a hard delete from the booking store, so `GET` still returns `404` as today; history survives.
- Legacy endpoints still accept stays longer than 90 nights (unchanged behaviour); for those legacy events the pricing snapshot is omitted (`priceQuote: null`) so the history store is never filled with an unbounded nightly breakdown.

## 5. Seasonal pricing seam

Booking creation/update resolves price through a `BookingPricing` service abstraction returning a per-night breakdown for `[checkIn, checkOut)`. Today it uses `cabin.nightlyRate × nights`; the resulting immutable price snapshot is stored in the history event and exposed through `GET /api/bookings/{id}/history`. Seasonal pricing later replaces only the pricing implementation — the endpoint, request/response DTOs, overlap logic, and idempotency flow stay unchanged.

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

- `200 OK` when the quote is calculated; `400 Bad Request` with field detail for missing/invalid `from`/`to`, `to <= from`, or a range longer than 90 nights; `404 Not Found` for an unknown cabin.
- Uses the same `BookingPricing` abstraction as booking creation, so seasonal pricing will flow through here automatically.
- Value: guests and the front desk can see the full cost and nightly breakdown before committing, reducing surprises and abandoned bookings; it also makes the seasonal-pricing seam visible to clients without a booking being created.

## 8. OpenAPI

The new operations are documented with request schemas and validation constraints, `Idempotency-Key` as a UUID, `201` with a `Location` header schema and `BookingResponse`, `400`/`404`/`405`/`409`/`415` responses referencing `ApiError` (including its `fields` map), and the history endpoint. A global OpenAPI customizer adds `405` to every operation and `415` to operations with a request body; operations with integer path or query parameters explicitly document `400`. Existing operations remain documented as they are (with those additive error responses).
