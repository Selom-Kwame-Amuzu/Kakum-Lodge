# Kakum Lodge: Cabins API

Starter repository for the **Spring Web Fundamentals** applied lab. Read the lab
brief alongside this repository; it explains the business, what you must deliver,
and how your work is assessed.

## What this is

The working, layered Spring Boot API (Spring Boot 4.1, JDK 21) that Kakum Lodge's front
desk uses today to list cabins and manage bookings: controller, service and repository
layers, request and response DTOs with validation, and a global error handler. It stores
data in memory.

## Running it

Needs JDK 21 and Maven.

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs the existing tests
```

If port 8080 is already taken, override it with the `SERVER_PORT` environment
variable or the `--server.port` argument, for example:

```bash
SERVER_PORT=9090 mvn spring-boot:run
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=9090
```

The API description is at `http://localhost:8080/swagger-ui.html` (or
`http://localhost:8080/v3/api-docs` for the JSON document).

## Quick examples

```bash
# Quote a stay (no booking is created)
curl "http://localhost:8080/api/cabins/3/quote?from=2027-01-08&to=2027-01-11"

# Retry-safe booking: generate a fresh UUID per booking attempt and reuse it
# when retrying the same request. A stay may cover at most 90 nights by default
# (configured by booking.max-stay-nights in application.properties).
BOOKING_KEY="$(uuidgen)"
curl -i -X POST http://localhost:8080/api/cabins/3/bookings \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $BOOKING_KEY" \
  -d '{"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":3,"guestName":"Test Guest Three","phone":"0200000003"}'

# Read the append-only history for that booking
curl "http://localhost:8080/api/bookings/3/history"
```

## The endpoints today

| Method | Path | What it does |
| --- | --- | --- |
| GET | `/api/cabins` | List the cabins |
| GET | `/api/cabins/{id}` | Fetch one cabin |
| POST | `/api/cabins` | Add a cabin |
| PUT | `/api/cabins/{id}` | Change a cabin |
| DELETE | `/api/cabins/{id}` | Remove a cabin |
| GET | `/api/bookings` | List bookings (optional `?cabinId=`) |
| GET | `/api/bookings/{id}` | Fetch one booking |
| POST | `/api/bookings` | Make a booking |
| PUT | `/api/bookings/{id}` | Change a booking |
| DELETE | `/api/bookings/{id}` | Cancel a booking |
| GET | `/api/bookings/{id}/history` | Read the append-only audit history of a booking |
| POST | `/api/cabins/{cabinId}/bookings` | Book a cabin reliably (requires a UUID `Idempotency-Key`) |
| GET | `/api/cabins/{cabinId}/quote` | Quote the price of a stay (`?from=&to=`, max 90 nights by default) |

The front desk depends on these endpoints, and the existing tests describe how they
behave today. Both must still hold when you are done.

## Configuration

- `server.port` (default `8080`) — override with `SERVER_PORT` or `--server.port`.
- `booking.max-stay-nights` (default `90`) — maximum nights for a booking or quote.
- `seed.cabins[*]` / `seed.bookings[*]` — seed data in `application.properties`.
  Guest names and phone numbers in the seed data are obviously synthetic placeholders.

## Documents

- `API_DESIGN.md` — resource model, URIs, status codes, and exact retry behaviour
- `DESIGN_RATIONALE.md` — why the retry-safety mechanism, status codes, and seasonal-pricing seam
- `TEST_NOTE.md` — what the tests cover, what they do not, and the baseline caveat
- `openapi.json` — generated OpenAPI snapshot served at `/v3/api-docs`

## What to hand in

- `API_DESIGN.md` — the design note (resource model, endpoints, retry contract, storage seams)
- `DESIGN_RATIONALE.md` — the design rationale
- `TEST_NOTE.md` — what the test suite covers and what it does not
- `openapi.json` — the generated OpenAPI description (also live at `/v3/api-docs`)
- Source code and tests under `src/`, with `mvn test` green

You will talk through your work in a live review.
