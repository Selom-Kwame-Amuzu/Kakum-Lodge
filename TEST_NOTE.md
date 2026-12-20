# Test Note

## What is covered

All existing tests (`CabinApiTest` and `BookingApiTest`) are unchanged and continue to pass.

`BookCabinApiTest` covers the new reliable booking endpoint `POST /api/cabins/{cabinId}/bookings`:

- **Happy path:** creates a booking, returns `201 Created`, sets `Location: /api/bookings/{id}`, returns the `BookingResponse` body, and persists the booking in the booking list.
- **Retry safety:** repeating the identical request with the same `Idempotency-Key` returns the same `201`, `Location`, and booking id and leaves the total booking count unchanged. UUID comparison is case-insensitive, so an upper-case replay of the same key is treated as the same request.
- **Concurrent retry safety:** two identical requests with the same key sent concurrently both return `201` with the same booking id, and only one booking is stored. A second test sends two *different* keys for the same cabin and overlapping dates concurrently and asserts exactly one `201` and one `409`, with only one booking stored.
- **Key conflict:** reusing a key with a different payload returns `409 Conflict`; reusing a key against a different cabin also returns `409`.
- **Failed attempt does not consume a key:** after an overlap conflict is resolved by deleting the blocking booking, retrying the exact same request with the same key succeeds.
- **Replay after delete:** replaying a key whose booking was deleted through the front desk returns `409 Conflict` and does not recreate the booking.
- **Overlap conflict:** a booking whose dates overlap an existing booking for the same cabin returns `409 Conflict`; back-to-back stays are allowed in both directions (new check-in equals old check-out, and new check-out equals old check-in).
- **Not found:** booking an unknown cabin returns `404 Not Found`.
- **Validation / bad input (all `400` with `ApiError`):** missing, blank, and non-UUID `Idempotency-Key` (including a non-canonical UUID form), `checkOut` equal to or before `checkIn`, a stay longer than 90 nights (and a boundary test accepting exactly 90 nights), guest count above cabin capacity, missing/invalid request fields, malformed JSON, a wrong JSON field type (`fields.guests`), and a non-numeric cabin id.
- **Uniform error shape:** live/MockMvc probes assert `ApiError` for unsupported media type (`415`), method not allowed (`405`), and an unknown route (`404`).
- **Booking history:** `GET /api/bookings/{id}/history` is tested for a created booking (one `CREATED` event with pricing snapshot; identical retry adds no event), for the full `CREATED` → `UPDATED` → `DELETED` lifecycle surviving the hard delete, for the seeded bookings' backfilled `CREATED` events, and for `404` on an unknown id.
- **Price quote endpoint:** `CabinQuoteApiTest` covers the flat-rate total and nightly breakdown, cabin-specific rates, booking list remaining unchanged, unknown cabin `404`, missing/malformed dates, `to` not after `from`, a range longer than 90 nights (`400`), and exactly 90 nights (`200`).

## What is not covered

- **Real network retries and client behaviour:** tests simulate retries through `MockMvc`; they do not exercise real network timeouts, proxies, or browser retry loops.
- **Persistence across restarts or multiple instances:** bookings, idempotency records, and history are in-memory. Restart durability, multi-instance coordination, and database-level constraints are not tested because no database is present.
- **Idempotency key TTL/cleanup:** keys live for the process lifetime; expiry or cleanup behaviour is not implemented or tested.
- **Failure-injection tests:** the rollback path after a failure between booking save and history/idempotency completion is implemented but not exercised by a dedicated throwing-mock test.
- **Seasonal pricing:** only the flat-rate pricing seam is implemented. `CabinQuoteApiTest` covers the quote endpoint's flat-rate total, per-night breakdown, and validation errors, but date-dependent seasonal rates are not implemented yet.
- **Legacy endpoint overlap/retry behaviour:** existing `POST /api/bookings` and `PUT /api/bookings/{id}` remain intentionally unchanged and still do not enforce overlap or idempotency rules; that limitation is by design for backward compatibility.
- **Other unhandled infrastructure errors:** authentication/authorization, rate limiting, and unexpected `500` responses are outside the current scope.

## Baseline caveat

The repository history does not contain the original starter application or its original `openapi.json` as a separate baseline commit: the first commit bundles the existing application together with `API_DESIGN.md`, and `openapi.json` first appears later as a generated snapshot. "Existing endpoints unchanged" is therefore verified against that first commit and the existing test classes (`CabinApiTest`, `BookingApiTest`), which are unchanged and pass, rather than against an independent copy of the starter spec.
