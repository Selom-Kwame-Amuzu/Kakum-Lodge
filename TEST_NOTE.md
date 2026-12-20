# Test Note

## What is covered

All existing tests (`CabinApiTest` and `BookingApiTest`) are unchanged and continue to pass.

`BookCabinApiTest` covers the new reliable booking endpoint `POST /api/cabins/{cabinId}/bookings`:

- **Happy path:** creates a booking, returns `201 Created`, sets `Location: /api/bookings/{id}`, returns the `BookingResponse` body, and persists the booking in the booking list.
- **Retry safety:** repeating the identical request with the same `Idempotency-Key` returns the same `201`, `Location`, and booking id and leaves the total booking count unchanged.
- **Concurrent retry safety:** two identical requests with the same key sent concurrently both return `201` with the same booking id, and only one booking is stored.
- **Key conflict:** reusing a key with a different payload returns `409 Conflict`; reusing a key against a different cabin also returns `409`.
- **Failed attempt does not consume a key:** after an overlap conflict is resolved by deleting the blocking booking, retrying the exact same request with the same key succeeds.
- **Overlap conflict:** a booking whose dates overlap an existing booking for the same cabin returns `409 Conflict`; back-to-back stays (check-out equals the next check-in) are allowed.
- **Not found:** booking an unknown cabin returns `404 Not Found`.
- **Validation / bad input (all `400` with `ApiError`):** missing `Idempotency-Key` (`fields["Idempotency-Key"]`), `checkOut` not after `checkIn`, guest count above cabin capacity, missing/invalid request fields, malformed JSON, and non-numeric cabin id.
- **Price quote endpoint:** `CabinQuoteApiTest` covers the flat-rate total and nightly breakdown, cabin-specific rates, booking list remaining unchanged, unknown cabin `404`, missing/malformed dates, and `to` not after `from`.

## What is not covered

- **Real network retries and client behaviour:** tests simulate retries through `MockMvc`; they do not exercise real network timeouts, proxies, or browser retry loops.
- **Persistence across restarts or multiple instances:** bookings, idempotency records, and history are in-memory. Restart durability, multi-instance coordination, and database-level constraints are not tested because no database is present.
- **Idempotency key TTL/cleanup:** keys live for the process lifetime; expiry or cleanup behaviour is not implemented or tested.
- **History read-back:** history events and pricing snapshots are recorded internally by `BookingHistoryRepository`, but there is no public history endpoint and no test asserting history contents through the API.
- **Seasonal pricing:** only the flat-rate pricing seam is implemented. `CabinQuoteApiTest` covers the quote endpoint's flat-rate total, per-night breakdown, and validation errors, but date-dependent seasonal rates are not implemented yet.
- **Legacy endpoint overlap/retry behaviour:** existing `POST /api/bookings` and `PUT /api/bookings/{id}` remain intentionally unchanged and still do not enforce overlap or idempotency rules; that limitation is by design for backward compatibility.
- **Other unhandled infrastructure errors:** authentication/authorization, rate limiting, and unexpected `500` responses are outside the current scope.
