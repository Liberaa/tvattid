# Tvättid

Laundry room booking for a Swedish housing association (*bostadsrättsförening*).
Residents see the week, book a slot in a couple of clicks and cancel it again;
the board blocks slots for service and sees who has booked what. There is a web
app for people and a JSON API for programs.

Built with **Java 21, Spring Boot 4, Spring Security, JPA/Hibernate, Flyway and
PostgreSQL**. The pages are server-rendered with Thymeleaf and work without any
JavaScript.

![The week view](docs/week.png)

The public demo runs a made-up association, *BRF Lönnen*. Log in with one click
as a resident (Anna) or a board member (Karin); everything resets every six hours.

## The rules

| Rule | Where it is kept |
| --- | --- |
| Five slots a day: 07–10, 10–13, 13–16, 16–19, 19–22 | `Slot` |
| A slot can be booked up to 14 days ahead, and until it starts | `BookingService` |
| A household (an apartment) holds at most 2 upcoming slots, and 1 per day | `BookingService`, under a row lock on the household |
| One booking per room and slot | a unique constraint in the database |
| Residents cancel their own household's slots before they start; the board can cancel any | `BookingService` |
| Only the board can block a slot, and only a free one | `@PreAuthorize` on `BookingService.block` |

The numbers live in `application.properties` (`tvattid.booking.*`), not in the code.

## How it is built

```
web/          Thymeleaf pages: the week, my bookings, the board, login
api/          REST API under /api/v1, errors as RFC 9457 problem details
booking/      the booking rules (BookingService) and the Booking entity
schedule/     builds a week: every slot, as the logged-in user may see it
board/        the board's overview
security/     two filter chains, the logged-in user, framing rules
household/, room/, user/   entities and repositories
demo/         the sample association, only with the demo profile
```

Controllers stay thin: they call a service and pick a page. Services own the
transactions and return plain records (`BookingView`, `WeekSchedule`), so no
page touches a lazy-loaded entity and `open-in-view` is off.

Some choices worth a closer look:

- **Two people booking the same slot at the same moment.** The service checks
  first, but the unique constraint `(room_id, booking_date, slot)` has the last
  word. The loser's insert fails, and the service turns that into a friendly
  "someone was quicker" message (HTTP 409 in the API).
- **Two people in one apartment booking at the same moment.** Counting the
  household's bookings and then inserting is a race too. Each booking locks the
  household's row first (`SELECT … FOR UPDATE`), so one household's bookings
  happen one at a time and the limit holds.
- **Time.** Every rule reads the time from an injected `Clock` set to
  Europe/Stockholm, so the tests can stop time at, say, Wednesday 08:30.
- **Two ways in.** `/api/**` uses HTTP Basic, no session and so no CSRF tokens;
  the pages use a login form, a session cookie and CSRF tokens in every form.
  API errors (401, 403, 409, 422) are all problem details with a `reason` field.
- **The schema belongs to Flyway.** Hibernate only validates that the entities
  match it (`ddl-auto=validate`).
- **Shown inside a portfolio.** `FRAME_ANCESTORS` lists the sites that may
  frame the demo (CSP `frame-ancestors`), and the demo's session cookie is
  `SameSite=None; Secure; Partitioned` so a login works inside the frame.

## Run it

You need Java 21 or newer.

```sh
# The demo on an in-memory database, nothing else to install
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

Open http://localhost:8080 and pick an account. Or run the whole thing on
PostgreSQL with Docker:

```sh
docker compose up
```

Without the demo profile the app expects PostgreSQL at `DATABASE_URL`
(default `jdbc:postgresql://localhost:5432/tvattid`, user and password
`tvattid`, as in `docker-compose.yml`).

## The API

Documented with OpenAPI at `/api-docs`. Log in with the same e-mail and password
as on the web:

```sh
curl -u anna.lindqvist@brflonnen.test:tvatt-demo http://localhost:8080/api/v1/rooms

curl -u anna.lindqvist@brflonnen.test:tvatt-demo \
     -H 'Content-Type: application/json' \
     -d '{"roomId": 1, "date": "2027-03-12", "slot": "EVENING"}' \
     http://localhost:8080/api/v1/bookings
```

| Method | Path | |
| --- | --- | --- |
| GET | `/api/v1/rooms` | the laundry rooms |
| GET | `/api/v1/rooms/{id}/week?date=` | every slot in a week, with its state |
| GET | `/api/v1/bookings` | your household's upcoming slots |
| POST | `/api/v1/bookings` | book: 201, or 409 if taken, 422 if a rule says no |
| DELETE | `/api/v1/bookings/{id}` | cancel: 204 |

## Tests

```sh
./mvnw verify
```

47 tests, and a coverage report in `target/site/jacoco`:

- `BookingServiceTest`: every rule, with mocks and a stopped clock
- `ScheduleServiceTest`: what residents and the board see in each slot
- `BookingApiTest`: status codes, problem details and validation (`@WebMvcTest`)
- `PostgresBookingTest`: on a real PostgreSQL. The Flyway schema, the unique
  slot, eight households booking the same slot at once (exactly one gets it)
  and one household trying to get past the limit with parallel requests
- `DemoSiteTest`: the whole app as a visitor uses it: login, CSRF, booking and
  cancelling, the board's page, framing headers and the API's Basic login

The PostgreSQL tests use an embedded PostgreSQL, so they need no Docker. GitHub
Actions runs everything on each push and then builds the Docker image and checks
that it starts.

## Deploy

The `Dockerfile` builds a small image that runs as a normal user. It records a
class data sharing archive during the build, which halves the start time. That
matters on free hosting that sleeps when nobody is using it. `render.yaml`
deploys the demo to Render: set `FRAME_ANCESTORS` to the site that shows it.
