# Design Rationale

## Retry-safety mechanism

I chose a client-supplied `Idempotency-Key` header on the new booking endpoint (`POST /api/cabins/{cabinId}/bookings`). The key is required and must be a canonical UUID; the service normalizes it to lower case and stores a fingerprint of the request (`cabinId`, `checkIn`, `checkOut`, `guests`, `guestName`, `phone`) together with the resulting booking snapshot.

Why this mechanism:

- **The client cannot know a server-generated booking id before the first response arrives.** A retry therefore cannot refer to the booking by id.
- **Matching on natural fields would be ambiguous.** For example, after a cancellation a guest might legitimately book the same cabin and dates again; a content-based deduplication rule cannot reliably tell that from a stale retry. An explicit key makes the client's intent unambiguous.
- **UUIDs remove accidental collisions and guessing.** A UUID is the standard client-generated identifier, is fixed-length and self-validating, and maps cleanly to `format: uuid` in OpenAPI. Short human-readable keys such as `key-1` are rejected with `400` and `fields["Idempotency-Key"]`.
- **Replay returns the original outcome.** For the same key and identical request, the service returns the original `201`, the same `Location` path, and the same `BookingResponse`. The client handles a lost response and a successful response with one code path. Fingerprint comparison uses the raw request fields, so a retry must send the same payload (no hidden trimming).
- **Replaying a deleted booking is refused.** If the front desk deleted the booking since it was created, a retry with that key returns `409 Conflict` rather than a `201` whose `Location` would immediately `404`.
- **Key misuse is rejected.** Reusing a key with a different payload or cabin returns `409 Conflict`, preventing a silent mismatch between what the client thinks it sent and what was stored.
- **Failed attempts do not consume the key.** A `400`, `404`, or `409` creates no booking and stores no idempotency record, so an overlap that is later cancelled can be retried with the same key. There is no key reservation to release; the record is written only after a successful create.
- **Concurrency is handled in the service layer.** Per-key locking serializes duplicate in-flight retries, and per-cabin locking makes the overlap check, pricing, insert, idempotency record, and history append atomic against different keys racing for the same cabin. The controller only validates HTTP input, delegates, and sets the `Location` header. Locks are fixed-size stripes, so memory is bounded regardless of traffic.
- **The writes are failure-atomic.** The price quote is computed before any write. If saving the idempotency record or appending history throws after the booking is saved, the booking and idempotency record are rolled back before the error propagates, so a retry cannot be turned into a phantom `409` overlap by a partial write.

This is an in-memory implementation, matching the existing application. The limitation is documented: keys, bookings, and history are lost on restart and are not shared across instances. A persistent deployment would add a unique constraint on the key and a database transaction, while keeping the same API contract.

## Status code choices

- **`201 Created`** for both a new booking and an idempotent replay. The response is the canonical `BookingResponse`, the same representation available at `GET /api/bookings/{id}`, and `Location` points to it. Returning the original status on replay keeps retries indistinguishable from the original success from the client's point of view.
- **`400 Bad Request`** for invalid input: Bean Validation failures, malformed JSON or a wrong JSON field type (with the field path in `fields`), a non-numeric path id, a missing/blank/non-UUID `Idempotency-Key`, `checkOut` not after `checkIn`, a stay longer than 90 nights, and guests exceeding the cabin's capacity. The response uses the existing `ApiError` shape with field-level detail in `fields` (for example `fields.checkOut`), so clients can show actionable errors.
- **`404 Not Found`** when the cabin in the path does not exist, when a booking or its history does not exist, and for an unknown route. The resource being addressed is missing; no booking is created.
- **`405 Method Not Allowed`** with an `Allow` header when a known path is called with the wrong verb, and **`415 Unsupported Media Type`** when the body is not JSON. Both use the `ApiError` shape, like `406 Not Acceptable`.
- **`409 Conflict`** for state conflicts rather than malformed input: overlapping dates for the same cabin, reuse of an idempotency key with a different request, or replay of a key whose booking has since been deleted. The dates may be individually valid, but they conflict with existing state.
- Existing front-desk endpoints keep their existing status codes and response shapes, including `201`, `200`, `204`, `400`, and `404`.

Every error response, including framework-generated `405`/`415`/unknown-route `404`, uses the same `ApiError` structure (`timestamp`, `status`, `error`, `message`, `fields`) and is documented in `openapi.json`.

## Absorbing seasonal pricing without a rewrite

Booking price calculation is behind the `BookingPricing` interface:

```java
PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut)
```

`BookingService` depends on that interface through constructor injection; today `FlatRateBookingPricing` implements it using `cabin.nightlyRate`. A quote contains the total, number of nights, and a per-night breakdown (`NightlyRate`), and each booking history event stores the immutable quote snapshot at the time of the mutation, readable through `GET /api/bookings/{id}/history`.

The same interface also bounds the work: `BookingPricing.MAX_STAY_NIGHTS` is 90, so neither a booking nor a quote can materialize an unbounded nightly list. Legacy front-desk endpoints still accept longer stays; their history event simply omits the price snapshot.

When seasonal pricing arrives, a new implementation can apply date-dependent rates to each night in `[checkIn, checkOut)` and be wired in as the `BookingPricing` bean. The following stay unchanged:

- the endpoint and request/response DTO contract
- overlap detection and idempotency logic in `BookingService`
- the pricing seam and history event model
- previously recorded history, which preserves the price that applied when the booking was made

If the business later wants totals exposed in responses, that can be added as an additive field on the response DTO rather than a redesign.

## History and backward compatibility

Historical events are stored separately from mutable booking state as append-only `CREATED`, `UPDATED`, and `DELETED` snapshots, readable at `GET /api/bookings/{id}/history`, so a hard delete of the current booking does not erase the audit trail. Seeded bookings get a `CREATED` event at startup, so every booking in the store can be reconstructed. Existing `POST`, `PUT`, and `DELETE /api/bookings` responses and status codes are unchanged, but they also record history events, so front-desk changes remain reconstructable.

The reliable booking flow lives on a new nested endpoint rather than changing legacy `POST /api/bookings`. The front desk can keep using its existing endpoints; the new guest-facing flow gets conflict detection and retry safety.
