# Trip Service API contract

Status: APPROVED on 2026-12-30. Based on SRS v0.5, diagrams 05 v2, 07 and 10, and the API conventions (docs/api/conventions.md).

Legend: [SRS] is a confirmed requirement. [REC] is a recommendation, not in the SRS. Decisions are in section 9.

## 1. Scope

Trip Service owns the static side of a journey: stops, buses with their seat layouts, routes, and trips [SRS FR-O1, FR-O2, FR-O3, FR-P2, FR-P3]. It uses the ten tables of diagram 05 section 5.2. It does not know about bookings. Which seats are held or sold is Booking Service's data.

It calls User Service once, to check a driver when an operator assigns one (section 4, trips). Booking Service calls Trip Service for the seat layout and to validate a booking (section 6).

Version 1 has no schedules (D3), no trip start, completion or cancellation (TC-10) and no Kafka events (TC-11). The operator dashboard is version 2, so in version 1 operators use these endpoints directly.

## 2. Concepts

- Ownership. Buses, routes and trips belong to the operator whose user id is in `operator_user_id`. That id is the `sub` claim of the access token. A resource of another operator gets the same 404 as one that does not exist, so nothing leaks. Stops belong to nobody (D2).
- Copy at creation. When a trip is created, the service copies the route's stops into `trip_stops`, and the bus's seats and neighbours into `trip_seats` and `trip_seat_adjacency` [D1]. After that, editing or deactivating the bus or the route does not change the trip. Every id that Booking Service stores (trip seat, trip stop) points into these copies.
- Time. Every timestamp in a response is UTC with `Z`. A calendar date in a request, as in search, is a date in Asia/Dhaka (UTC+6, no daylight saving).
- Money. A string with two decimals, next to a `currency` field (`BDT`). One flat fare per seat for the whole trip [D6].
- Cities are plain text on stops [D2]. Matching ignores case and surrounding spaces.
- Paging, errors and value formats are those of the conventions (sections 2, 5 and 6).

## 3. Endpoints

All paths start with `/api/v1`. "Logged in" means any valid access token.

| Method and path | Who | Purpose | Success |
|---|---|---|---|
| `POST /stops` | Operator | Create a stop [SRS FR-O2] | 201 |
| `GET /stops` | Logged in | List stops, optionally of one city | 200 |
| `GET /stops/{id}` | Logged in | One stop | 200 |
| `POST /buses` | Operator | Create a bus with its seats and neighbours [SRS FR-O1] | 201 |
| `GET /buses` | Operator | List own buses | 200 |
| `GET /buses/{id}` | Operator | Own bus with its layout | 200 |
| `PUT /buses/{id}` | Operator | Replace the bus data and layout [SRS FR-O1] | 200 |
| `POST /routes` | Operator | Create a route with ordered stops [SRS FR-O2] | 201 |
| `GET /routes` | Operator | List own routes | 200 |
| `GET /routes/{id}` | Operator | Own route with its stops | 200 |
| `PATCH /routes/{id}` | Operator | Activate or deactivate a route | 200 |
| `POST /trips` | Operator | Create a trip [SRS FR-O3] | 201 |
| `PATCH /trips/{id}` | Operator | Change the driver or the fare | 200 |
| `GET /trips/own` | Operator | List own trips | 200 |
| `GET /trips` | Logged in | Search trips [SRS FR-P2] | 200 |
| `GET /trips/{id}` | Logged in | Trip details [SRS FR-P3] | 200 |

`GET /trips/own` and `GET /trips/{id}` do not clash, because an id is a UUID.

Internal, not reachable through the gateway: `GET /internal/v1/trips/{id}/seats` and `POST /internal/v1/trips/{id}/validate-booking` (section 6).

## 4. Details

### POST /stops

```json
{ "name": "Kallyanpur", "city": "Dhaka", "latitude": 23.7795, "longitude": 90.3612 }
```

Response 201:

```json
{
  "id": "7a1d0c52-3b8e-4f6a-9d21-0c5e8b7a4f10",
  "name": "Kallyanpur",
  "city": "Dhaka",
  "latitude": 23.7795,
  "longitude": 90.3612
}
```

A stop is shared by all operators and cannot be edited or deleted in v1 (TC-2). Errors: 403 `FORBIDDEN` for non-operators, 409 `STOP_EXISTS` (a stop with the same city and name exists, ignoring case), 422 `VALIDATION_FAILED`.

### GET /stops and GET /stops/{id}

`GET /stops` is a page as in the conventions. Query: `city` (optional, matched ignoring case), `page`, `size`. Sorted by city, then name. Each item has the shape of the response above. `GET /stops/{id}` returns one stop, or 404.

### POST /buses

`col_no` may leave a gap for the aisle. `adjacent_pairs` lists the seats that sit side by side, by seat number [SRS FR-O1, BR-14]. Each pair is given once, in any order.

```json
{
  "registration_number": "DHAKA METRO BA 11-1234",
  "bus_type": "AC",
  "seats": [
    { "seat_number": "A1", "row_no": 1, "col_no": 1 },
    { "seat_number": "A2", "row_no": 1, "col_no": 2 },
    { "seat_number": "A3", "row_no": 1, "col_no": 4 },
    { "seat_number": "A4", "row_no": 1, "col_no": 5 }
  ],
  "adjacent_pairs": [["A1", "A2"], ["A3", "A4"]]
}
```

Response 201:

```json
{
  "id": "9b4e7c21-5a8d-4f30-b6e1-3c7a2d9f8e50",
  "registration_number": "DHAKA METRO BA 11-1234",
  "bus_type": "AC",
  "active": true,
  "seat_count": 4,
  "seats": [
    { "seat_number": "A1", "row_no": 1, "col_no": 1 },
    { "seat_number": "A2", "row_no": 1, "col_no": 2 },
    { "seat_number": "A3", "row_no": 1, "col_no": 4 },
    { "seat_number": "A4", "row_no": 1, "col_no": 5 }
  ],
  "adjacent_pairs": [["A1", "A2"], ["A3", "A4"]]
}
```

Errors: 403, 409 `REGISTRATION_EXISTS` (the registration number is already used, ignoring case), 422.

### GET /buses and GET /buses/{id}

`GET /buses` is a page of the caller's own buses. Query: `active` (optional boolean), `page`, `size`. Each item has `id`, `registration_number`, `bus_type`, `active` and `seat_count`, without the layout. `GET /buses/{id}` returns the full shape above, or 404.

### PUT /buses/{id}

Replaces everything: registration number, bus type, `active`, seats and adjacent pairs. The body is that of `POST /buses` plus `"active": true` or `false`. Response 200 with the full shape. Existing trips keep their own copy of the layout, so editing a bus never changes a trip that already exists [D1, TC-4]. A bus is never deleted. Set `active` to false instead, and no new trip can use it. Errors: 403, 404, 409 `REGISTRATION_EXISTS`, 422.

### POST /routes

`stops` is in route order. The position in the list is the stop sequence, starting at 1. Distances are in kilometres from the first stop. `minutes_from_departure` is the planned time from the start of the trip to that stop.

```json
{
  "name": "Dhaka to Chattogram",
  "stops": [
    { "stop_id": "7a1d0c52-3b8e-4f6a-9d21-0c5e8b7a4f10", "distance_from_start_km": 0, "minutes_from_departure": 0 },
    { "stop_id": "c4f7a1e2-6b3d-4a98-b0c5-2d8e9f1a3b67", "distance_from_start_km": 12.5, "minutes_from_departure": 40 },
    { "stop_id": "3e9b6f18-a2c4-4d07-8b35-1f6c9d2e7a44", "distance_from_start_km": 247, "minutes_from_departure": 420 }
  ]
}
```

Response 201:

```json
{
  "id": "5d2a8f3c-1e7b-4c96-a4d0-8b3f6e9c2a15",
  "name": "Dhaka to Chattogram",
  "active": true,
  "stops": [
    { "sequence": 1, "stop_id": "7a1d0c52-3b8e-4f6a-9d21-0c5e8b7a4f10", "name": "Kallyanpur", "city": "Dhaka", "distance_from_start_km": 0, "minutes_from_departure": 0 },
    { "sequence": 2, "stop_id": "c4f7a1e2-6b3d-4a98-b0c5-2d8e9f1a3b67", "name": "Sayedabad", "city": "Dhaka", "distance_from_start_km": 12.5, "minutes_from_departure": 40 },
    { "sequence": 3, "stop_id": "3e9b6f18-a2c4-4d07-8b35-1f6c9d2e7a44", "name": "Dampara", "city": "Chattogram", "distance_from_start_km": 247, "minutes_from_departure": 420 }
  ]
}
```

A stop id that does not exist gives a 422 with the field `stops[1].stop_id`, where the number is the position in the list, starting at 0. Errors: 403, 422.

### GET /routes, GET /routes/{id} and PATCH /routes/{id}

`GET /routes` is a page of the caller's own routes. Query: `active` (optional boolean), `page`, `size`. Each item has `id`, `name`, `active`, the first and last stop names and `stop_count`. `GET /routes/{id}` returns the full shape above, or 404.

`PATCH /routes/{id}` takes `{ "active": false }` and returns the full shape. A route cannot be edited otherwise: create a new one (TC-3). Existing trips keep their copy of the stops. A deactivated route cannot be used for a new trip.

### POST /trips

```json
{
  "route_id": "5d2a8f3c-1e7b-4c96-a4d0-8b3f6e9c2a15",
  "bus_id": "9b4e7c21-5a8d-4f30-b6e1-3c7a2d9f8e50",
  "driver_id": "2f6b1c0e-5a3d-4e0b-9c1a-7d8e4f1b2a33",
  "departure_time": "2026-12-30T08:00:00Z",
  "fare_amount": "1250.00",
  "currency": "BDT"
}
```

`driver_id` is optional (TC-6). `currency` is optional and defaults to `BDT`. The service:

- checks that the route and the bus belong to the caller and are active. For a missing or foreign id the answer is the same 422, on the field `route_id` or `bus_id`;
- sets `estimated_arrival_time` to the departure time plus the minutes of the last stop. The client does not send it;
- copies the stops, each with `scheduled_time` equal to the departure time plus its minutes, and the seats with their neighbours [D1];
- takes `operator_name` from the `name` claim of the access token (TC-13);
- sets the status to `SCHEDULED`;
- if `driver_id` is given, asks User Service whether it is an active driver of this operator, with a 1 second timeout and no retry [diagram 10]. A driver that is not valid gives a 422 on `driver_id`. If User Service cannot answer, the answer is 503 `DEPENDENCY_UNAVAILABLE` with `Retry-After`, and no trip is created.

Response 201 is the trip as the owner sees it (see GET /trips/{id}). Errors: 403, 409 `BUS_BUSY` (the bus is on another trip whose time overlaps), 409 `DRIVER_BUSY` (the same for the driver), 422, 503.

### PATCH /trips/{id}

```json
{ "driver_id": "2f6b1c0e-5a3d-4e0b-9c1a-7d8e4f1b2a33", "fare_amount": "1300.00" }
```

Both fields are optional. `"driver_id": null` removes the driver. Nothing else can change (TC-5). A new fare applies to bookings made after the change, because a booking keeps its own copy of the fare [SRS BR-7]. The driver check is the same as in `POST /trips`. A trip that has already departed cannot be changed: 409 `CONFLICT`. Response 200 with the trip as the owner sees it. Errors: 403, 404, 409 `DRIVER_BUSY`, 409 `CONFLICT`, 422, 503.

### GET /trips/own

A page of the caller's own trips, latest departure first. Query: `status` (optional), `from_date` and `to_date` (optional, inclusive, dates in Asia/Dhaka), `page`, `size`. Each item has the fields of the trip detail except `stops`.

### GET /trips (search)

Query: `from_city`, `to_city`, `date` (all required), `page`, `size`. `date` is written `2026-12-30` and means the calendar date in Asia/Dhaka on which the trip departs.

A trip matches when all of these hold [TC-8]:

- its status is `SCHEDULED` and its departure time is in the future;
- the date of its departure time, in Asia/Dhaka, equals `date`;
- it has a stop in `from_city` that comes before a stop in `to_city`.

Results are sorted by departure time, earliest first. `boarding_stops` are the stops of `from_city` that come before at least one stop of `to_city`. `dropoff_stops` are the stops of `to_city` that come after at least one stop of `from_city`. The ids are trip stop ids, which a booking uses later. `seat_count` is the number of seats on the bus. How many are free is Booking Service's information (TC-1).

```json
{
  "items": [
    {
      "id": "e1f35a8d-4c2b-47d9-9a60-5b8c1d3e7f92",
      "operator_name": "Green Line",
      "bus_type": "AC",
      "departure_time": "2026-12-30T08:00:00Z",
      "estimated_arrival_time": "2026-12-30T15:00:00Z",
      "fare_amount": "1250.00",
      "currency": "BDT",
      "seat_count": 4,
      "boarding_stops": [
        { "id": "0b8d3a67-9c4e-4a1f-8e25-6d7b1c9a3f40", "sequence": 1, "name": "Kallyanpur", "scheduled_time": "2026-12-30T08:00:00Z" },
        { "id": "6c2e9f14-7a5d-4b83-a1d6-4e0f8b3c5d21", "sequence": 2, "name": "Sayedabad", "scheduled_time": "2026-12-30T08:40:00Z" }
      ],
      "dropoff_stops": [
        { "id": "d93a5e70-1b4c-4f82-9e06-7a2c8d1b6f35", "sequence": 3, "name": "Dampara", "scheduled_time": "2026-12-30T15:00:00Z" }
      ]
    }
  ],
  "page": 0,
  "size": 20,
  "total_items": 1,
  "total_pages": 1
}
```

No match is a 200 with `"items": []`. Errors: 401, 422 (a missing or malformed parameter, or the same city twice).

### GET /trips/{id}

Trip details [SRS FR-P3]. Any logged-in user can read any trip, whatever its status. The fields:

| Field | Seen by |
|---|---|
| `id`, `operator_name`, `bus_type`, `departure_time`, `estimated_arrival_time`, `fare_amount`, `currency`, `status`, `seat_count`, `stops` | Everyone |
| `route` (`id`, `name`), `bus` (`id`, `registration_number`), `driver_id`, `created_at` | The operator who owns the trip |

A passenger never sees the driver, the bus registration number or the route id.

```json
{
  "id": "e1f35a8d-4c2b-47d9-9a60-5b8c1d3e7f92",
  "operator_name": "Green Line",
  "bus_type": "AC",
  "departure_time": "2026-12-30T08:00:00Z",
  "estimated_arrival_time": "2026-12-30T15:00:00Z",
  "fare_amount": "1250.00",
  "currency": "BDT",
  "status": "SCHEDULED",
  "seat_count": 4,
  "stops": [
    {
      "id": "0b8d3a67-9c4e-4a1f-8e25-6d7b1c9a3f40",
      "sequence": 1,
      "name": "Kallyanpur",
      "city": "Dhaka",
      "latitude": 23.7795,
      "longitude": 90.3612,
      "distance_from_start_km": 0,
      "scheduled_time": "2026-12-30T08:00:00Z"
    }
  ]
}
```

The list in the example is cut to one stop. A real answer has every stop of the trip. For the owner, the same object also has the extra fields of the table. Errors: 401, 404.

## 5. Validation rules

| Field | Rule |
|---|---|
| Stop `name` | 2 to 100 characters, trimmed. |
| Stop `city` | 2 to 60 characters, trimmed. |
| `latitude`, `longitude` | Numbers, latitude from -90 to 90 and longitude from -180 to 180. |
| `registration_number` | 3 to 30 characters, trimmed. Unique over all buses, ignoring case. |
| `bus_type` | 2 to 40 characters. Free text, chosen from a list in the operator UI later. |
| `seats` | 1 to 60 seats (TC-14). |
| `seat_number` | 1 to 10 letters and digits. Unique within the bus, ignoring case. |
| `row_no`, `col_no` | `row_no` from 1 to 30 and `col_no` from 1 to 10. No two seats of a bus share the same row and column (TC-15). |
| `adjacent_pairs` | Each pair has two different seat numbers of this bus. A pair appears once, in either order. |
| Route `name` | 2 to 100 characters, trimmed. |
| Route `stops` | 2 to 30 stops (TC-14), each stop once. The first has distance 0 and minutes 0. Distances and minutes then strictly increase. Minutes are whole numbers. |
| `departure_time` | UTC timestamp in the future, at most 365 days ahead (TC-14). |
| `fare_amount` | Decimal string with two decimals, from `0.00` to `100000.00` (TC-14). |
| `currency` | `BDT` in v1. |
| `date`, `from_date`, `to_date` | `YYYY-MM-DD`. |
| `from_city`, `to_city` | 2 to 60 characters. They must differ, ignoring case. |
| `page`, `size` | As in the conventions: `size` is at most 100, the default is 20. |

## 6. Internal endpoints for Booking Service

Both paths start with `/internal/v1`. The gateway has no route for them, and in v1 the service does not require a token on them (TC-12, as in ADR 0001 for the User Service). Booking Service calls them with a 1 second timeout and may retry once, because neither call changes anything [diagram 10, section 6].

### GET /internal/v1/trips/{id}/seats

The seat layout of one trip, for the seat map [diagram 07]. Trip seats never change after the trip is created, so Booking Service may cache the answer for the life of the trip.

```json
{
  "trip_id": "e1f35a8d-4c2b-47d9-9a60-5b8c1d3e7f92",
  "seats": [
    { "id": "a3c71f5e-2d9b-4e86-b407-8f1d6a2c9e35", "seat_number": "A1", "row_no": 1, "col_no": 1 },
    { "id": "d8e24b69-0c7a-4f13-95b2-1a6e3d8f7c04", "seat_number": "A2", "row_no": 1, "col_no": 2 }
  ],
  "adjacent_pairs": [
    { "seat_id": "a3c71f5e-2d9b-4e86-b407-8f1d6a2c9e35", "adjacent_seat_id": "d8e24b69-0c7a-4f13-95b2-1a6e3d8f7c04" }
  ]
}
```

The example is cut to two seats. Errors: 404 `NOT_FOUND`.

### POST /internal/v1/trips/{id}/validate-booking

Booking Service calls this before it creates a hold [D5]. It sends the seats and the stops the passengers chose. Trip Service checks them and returns what Booking must copy into the booking [SRS BR-7]. It changes nothing.

```json
{
  "seats": [
    {
      "trip_seat_id": "a3c71f5e-2d9b-4e86-b407-8f1d6a2c9e35",
      "boarding_stop_id": "0b8d3a67-9c4e-4a1f-8e25-6d7b1c9a3f40",
      "dropoff_stop_id": "d93a5e70-1b4c-4f82-9e06-7a2c8d1b6f35"
    }
  ]
}
```

The list has 1 to 60 entries. The limit of 4 seats per booking is Booking Service's rule [SRS DEC-1], not checked here. Response 200:

```json
{
  "trip": {
    "id": "e1f35a8d-4c2b-47d9-9a60-5b8c1d3e7f92",
    "status": "SCHEDULED",
    "departure_time": "2026-12-30T08:00:00Z",
    "fare_amount": "1250.00",
    "currency": "BDT"
  },
  "snapshot": {
    "operator_name": "Green Line",
    "route_name": "Dhaka to Chattogram",
    "from_city": "Dhaka",
    "to_city": "Chattogram",
    "bus_type": "AC",
    "bus_registration_number": "DHAKA METRO BA 11-1234"
  },
  "seats": [
    {
      "trip_seat_id": "a3c71f5e-2d9b-4e86-b407-8f1d6a2c9e35",
      "seat_number": "A1",
      "boarding_stop": { "id": "0b8d3a67-9c4e-4a1f-8e25-6d7b1c9a3f40", "sequence": 1, "name": "Kallyanpur" },
      "dropoff_stop": { "id": "d93a5e70-1b4c-4f82-9e06-7a2c8d1b6f35", "sequence": 3, "name": "Dampara" },
      "fare_amount": "1250.00"
    }
  ]
}
```

`from_city` and `to_city` are the cities of the first and the last stop of the trip. Errors:

- 404 `NOT_FOUND`: the trip does not exist.
- 409 `TRIP_NOT_BOOKABLE`: the status is not `SCHEDULED`, or the departure time has passed (TC-9).
- 422 `VALIDATION_FAILED`: one error per bad entry. The field is `seats[0].trip_seat_id` ("does not belong to this trip"), `seats[0].boarding_stop_id` or `seats[0].dropoff_stop_id` ("does not belong to this trip"), or `seats[0].dropoff_stop_id` again ("must come after the boarding stop", [SRS BR-18]).

## 7. Security notes

- Every endpoint except `/actuator/health` and `/internal/**` needs a valid access token. Trip Service checks the signature and expiry itself, with the public key from `GET /api/v1/auth/jwks.json` of User Service, until a gateway exists.
- Stops are readable by any logged-in user. Everything under `/buses`, `/routes`, and every write on `/trips` and `/stops`, needs the role `OPERATOR`: 403 `FORBIDDEN` otherwise.
- A bus, route or trip of another operator gives 404, the same as a missing one.
- A passenger never receives the driver id, the bus registration number or the route id.
- Trip Service stores no phone number, email or gender. The operator name is the only personal-looking value, and it is a business name chosen by the operator.
- Rate limits arrive with the gateway in version 2.

## 8. Errors specific to this service

| Code | Status | When |
|---|---|---|
| `STOP_EXISTS` | 409 | A stop with the same city and name exists. |
| `REGISTRATION_EXISTS` | 409 | The bus registration number is already used. |
| `BUS_BUSY` | 409 | The bus is on another trip whose time overlaps [TC-7]. |
| `DRIVER_BUSY` | 409 | The driver is on another trip whose time overlaps [TC-7]. |
| `TRIP_NOT_BOOKABLE` | 409 | Internal call: the trip is not `SCHEDULED`, or it has departed. |

The other cases use the common codes of the conventions: `VALIDATION_FAILED` with an `errors` list, `NOT_FOUND`, `FORBIDDEN`, `CONFLICT` for editing a trip that has departed, and `DEPENDENCY_UNAVAILABLE` (503, with `Retry-After`) when User Service cannot confirm a driver.

Two trips overlap when their time spans, from departure to estimated arrival, share any moment. A bus or a driver can start a trip at the exact moment another one ends. There is no turnaround buffer in v1.

## 9. Decisions taken on 2026-12-29 and 2026-12-30, all accepted as recommended

TC-15 was added while writing this contract and accepted on 2026-12-30.

| ID | Question | Decision |
|---|---|---|
| TC-1 | Who supplies "seats left" [SRS FR-P3]? | Trip returns `seat_count`. Booking Service will offer a batch availability call, and the app combines the two. Trip does not call Booking. |
| TC-2 | Can stops be edited? | No. Stops are shared by all operators (D2), so they are create and read only in v1. A typo means a new stop. |
| TC-3 | Can routes be edited? | No. A route can be created, read and deactivated. A changed route is a new route. |
| TC-4 | Can buses be edited? | Yes, with `PUT /buses/{id}`, which replaces the layout. A bus is deactivated, not deleted. |
| TC-5 | What can change on a trip? | The driver and the fare only. Bus, route and departure time are fixed. |
| TC-6 | Is a driver required at creation? | No. A driver is assigned later and checked with User Service (1 second, no retry). If the check fails, the answer is 503. |
| TC-7 | Overlapping trips. | One bus and one driver cannot be on trips whose time spans overlap: 409. No turnaround buffer. |
| TC-8 | What does search match? | City text without case, a stop in `from_city` before a stop in `to_city`, the Asia/Dhaka date of the departure, only future `SCHEDULED` trips, earliest departure first, paged. Any logged-in user can search. |
| TC-9 | When is a trip bookable? | While its status is `SCHEDULED` and its departure time is in the future. |
| TC-10 | Start, complete and cancel a trip. | Not in v1 (no driver app, no cancellation, Q1). The other statuses stay in the schema and are unused. |
| TC-11 | Kafka events from Trip Service. | None in v1. The outbox table comes with Kafka in version 2. |
| TC-12 | Protection of the internal endpoints. | No token required at service level in v1, as in ADR 0001. Service tokens are a version 2 item. |
| TC-13 | Source of `operator_name` (Q9). | The `name` claim of the operator's token, copied when the trip is created. |
| TC-14 | Size limits. | 1 to 60 seats per bus, 2 to 30 stops per route, a departure at most 365 days ahead, a fare from 0.00 to 100000.00. |
| TC-15 | Seats on the same spot. | Not accepted: no two seats of a bus share a row and a column. Added during the contract review. |
