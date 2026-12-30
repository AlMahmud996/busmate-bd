# BusMate BD

A bus reservation and live tracking platform for Bangladesh. Passengers search
trips, pick seats on an interactive map, pay (mocked), and share a live
tracking link with relatives. Operators manage routes, buses and trips, and
drivers send GPS positions from a mobile browser.

This is a learning project built to practise microservices, concurrency
control and event-driven design with Spring Boot.

## Status

The design of the booking core is done: requirements (SRS v0.5), diagrams 01 to
11 and the API contract for the User Service. The local infrastructure
(PostgreSQL, Redis, Kafka) runs in Docker.

The User Service is built and tested: register, login, refresh with rotation,
the public key as a JWKS, the own-account endpoints, driver accounts and the
internal driver check. The passenger app uses it for login, registration and the
profile page. Its search and seat screens are still demo data. The Trip Service
contract is approved, and the Trip Service is next, then the Booking Service.

The first version has no gateway, simulates payment inside the Booking Service
and uses polling instead of WebSockets. Tracking, the operator dashboard, the
driver app, the gateway and the Kafka events come in version 2.

## Planned architecture

Backend services (Java, Spring Boot): API Gateway, User, Trip, Booking,
Payment, Tracking, Notification. Each service owns its own data.
Infrastructure: PostgreSQL, Redis (seat holds), Kafka (events).
Frontends (React, Vite): passenger app, operator dashboard, driver app.

Planned ports for the services on your machine:

| Service | Port | In the first version |
|---|---|---|
| API Gateway | 8080 | no |
| User | 8081 | yes |
| Trip | 8082 | yes |
| Booking | 8083 | yes |
| Payment | 8084 | no, simulated inside Booking |
| Tracking | 8085 | no |
| Notification | 8086 | no |

Only the User Service exists so far.

## Repository layout

- backend/: Spring Boot services
- frontend/: React applications
- infrastructure/: configuration for PostgreSQL, Redis, Kafka and monitoring
- docs/: requirements, architecture, diagrams, API contracts, ADRs
- scripts/: helper scripts
- docker-compose.yml: the local infrastructure

## Running the infrastructure

You need Docker with the Compose plugin, `openssl`, and about 2.5 GB of free
RAM. `psql` is optional and is used by the checks.

First time:

```bash
./scripts/make-env.sh        # creates .env with random passwords
./scripts/infra.sh up        # starts PostgreSQL, Redis and Kafka, creates the topics
./scripts/infra.sh check     # confirms that everything works
```

Every day:

```bash
./scripts/infra.sh status    # container health and memory use
./scripts/infra.sh down      # stop everything, keep the data
./scripts/infra.sh psql user # a psql shell in user_db (also: trip, booking, ...)
./scripts/infra.sh redis     # a redis-cli shell
./scripts/infra.sh reset     # delete all local data, asks first
```

Other scripts:

```bash
./scripts/make-keys.sh                    # RSA 2048 key pair for signing tokens, into keys/ (not committed)
./scripts/svc.sh user-service test        # run Maven goals for one service, with .env loaded
./scripts/seed-operator.sh <phone> "Name" # create an operator account, prints a generated password once
```

Ports, all bound to 127.0.0.1 only:

| Service | Port on your machine | Memory limit |
|---|---|---|
| PostgreSQL (six databases) | 5433 | 512 MB |
| Redis | 6380 | 128 MB |
| Kafka | 9092 | 768 MB |

Change a port in `.env` if it clashes with something else. Services that run
on your machine connect to `localhost` with those ports. The settings for each
service are in `.env`, which is never committed.

The containers restart on their own after a reboot or a Docker restart
(`restart: unless-stopped`). `infra.sh down` still removes them. Run
`./scripts/infra.sh check` before the tests, because the database tests fail
with "Connection refused" when the stack is down.

## Documentation

- docs/requirements/SRS.md: what the system must do
- docs/diagrams/: architecture diagrams and the reasoning behind them
- docs/api/: API conventions and service contracts
- docs/adr/: why the code is the way it is, one decision per file

## Workflow

Work happens on short-lived branches (feature/..., fix/..., docs/..., infra/...)
and is merged into main. Commits follow Conventional Commits, for example
feat(booking): add Redis seat hold.
