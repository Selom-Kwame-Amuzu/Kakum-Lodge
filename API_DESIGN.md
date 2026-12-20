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
- `guestName`: `@NotBlank @Size(max = 100)`
- `phone`: `@NotBlank` and matches `^\+?[0-9]{7,15}$` (7 to 15 digits, optional leading `+`)
- `checkOut` must be strictly after `checkIn` → `400`, `fields.checkOut`
- A stay may cover **at most the configured maximum** (90 nights by default, `booking.max-stay-nights`) → `400`, `fields.checkOut`. The same rule is enforced by `StayValidator` for pricing and quotes; `FlatRateBookingPricing` throws `BadRequestException` with a field map rather than a generic `IllegalArgumentException`.
- `guests` must not exceed the cabin's `sleeps` → `400`, `fields.guests`
- Cabin names (`CabinRequest.name`) are `@NotBlank @Size(max = 100)` → `400`, `fields.name`
- Dates are half-open `[checkIn, checkOut)`: two stays overlap iff `a.checkIn < b.checkOut && b.checkIn < a.checkOut`. Back-to-back stays (checkout day = next check-in, in either direction) are allowed.
- Past dates are not rejected (the front desk may backfill; avoids date-dependent behavior).

**Responses**

| Status | When | Body / headers |
| --- | --- | --- |
| `201 Created` | Booking created — or an idempotent replay of a successful create | `Location: {base}/api/bookings/{id}`; body is the existing `BookingResponse` (identical to `GET /api/bookings/{id}`) |
| `400 Bad Request` | Bean Validation failure, malformed JSON or wrong JSON field type, missing/blank/non-UUID `Idempotency-Key`, `checkOut <= checkIn`, stay longer than the configured maximum (90 nights by default), `guests > cabin.sleeps` | `ApiError` with `fields` populated |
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

The stores also expose atomic operations for the same invariants so the service does not rely on a fragile check-then-act sequence: `BookingRepository.saveIfNoOverlap` checks and inserts in one synchronized step, `IdempotencyRepository.saveIfAbsent` uses `putIfAbsent` and returns the existing winner if another request already stored the key, and `BookingHistoryRepository.append` assigns ids and appends under one lock so event ids stay in append order. If `saveIfAbsent` reports an existing winner, the service deletes only its own candidate booking and answers from the winner; on a later failure, rollback removes the idempotency record only if it still points at this request (`deleteIfSame`), so it can never delete another request's record.

The critical section is mutually exclusive and failure-atomic: the price quote is computed before any write, and if saving the idempotency record or appending history throws, the booking and idempotency record are removed before the exception propagates. Any other unexpected exception is logged with its stack trace and returned as a generic `500` `ApiError` by `GlobalExceptionHandler`.

### Documented limitation and storage seams

The current app is in-memory; idempotency records, bookings, and history are lost on restart and are not shared across instances. Keys live for the process lifetime. A database-backed deployment would keep the same contract while moving the invariants into the datastore:

- `BookingRepository.existsOverlap` scans bookings in memory; a real datastore would replace it with a range/exclusion constraint (for example a PostgreSQL exclusion constraint on `cabin_id` and `daterange(check_in, check_out, '[)')`) inside the insert transaction.
- `BookingRepository.findByCabinId` currently calls `findAll()` and filters in memory (an N+1-style full scan); a real datastore would index `(cabin_id, check_in, check_out)` and query on `cabin_id`.
- `IdempotencyRepository.saveIfAbsent` maps to a unique key constraint on the idempotency key, and the booking/idempotency/history writes map to one database transaction.

## 4. Booking history

- Append-only store, separate from mutable booking state.
- Readable through `GET /api/bookings/{id}/history`, including after a hard delete of the booking.
- Existing `POST/PUT/DELETE /api/bookings` behaviour and responses remain exactly as they are, but those service mutations also append history events (full snapshot before/after as appropriate), so front-desk changes are reconstructable too.
- Existing `DELETE /api/bookings/{id}` remains a hard delete from the booking store, so `GET` still returns `404` as today; history survives.
- Legacy endpoints still accept stays longer than the configured `booking.max-stay-nights` (unchanged behaviour); for those legacy events the pricing snapshot is omitted (`priceQuote: null`) so the history store is never filled with an unbounded nightly breakdown.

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

- `200 OK` when the quote is calculated; `400 Bad Request` with field detail for missing/invalid `from`/`to`, `to <= from`, or a range longer than the configured maximum (90 nights by default); `404 Not Found` for an unknown cabin.
- Implemented in a dedicated `QuoteService` that depends on `CabinRepository`, `StayValidator`, and the `BookingPricing` abstraction, so the quote endpoint does not drag in booking or idempotency concerns. Seasonal pricing flows through here automatically.
- Value: guests and the front desk can see the full cost and nightly breakdown before committing, reducing surprises and abandoned bookings; it also makes the seasonal-pricing seam visible to clients without a booking being created.

## 8. OpenAPI

The new operations are documented with request schemas and validation constraints (including the phone pattern and cabin/guest name length bounds), `Idempotency-Key` as a UUID, `201` with a `Location` header schema and `BookingResponse`, `400`/`404`/`405`/`409`/`415` responses referencing `ApiError` (including its `fields` map), and the history endpoint with `priceQuote` marked nullable. A global OpenAPI customizer adds `405`, `406`, and (for operations with a request body) `415` as `ApiError` responses, matching the description claim that all framework errors use that shape; operations with integer path or query parameters explicitly document `400`. Existing operations remain documented as they are (with those additive error responses).

## 9. Configuration and seed data

- `booking.max-stay-nights` (default `90`) replaces the old hardcoded stay limit and is bound through `BookingProperties`.
- Seed cabins and bookings live in `application.properties` under `seed.cabins[*]` and `seed.bookings[*]` and are bound through `SeedProperties`; the repositories expose `resetToSeed()` for tests.
- Seed guest names and phone numbers are obviously synthetic placeholders (`Test Guest One`, `0000000001`, `Test Guest Two`, `0000000002`) so no realistic personal data is committed.
