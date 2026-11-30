# Kezara Platform API (v1)

Base URL (local): `http://localhost:8080`. Interactive docs: `/swagger-ui.html` (OpenAPI JSON at `/v3/api-docs`). Turn these off in production with `SWAGGER_ENABLED=false`.

All bodies are JSON (`Content-Type: application/json`). Times are ISO-8601 UTC (`2026-11-20T18:04:11Z`).

## 1. Who calls what

| Caller | Endpoints | Credential |
|---|---|---|
| Node frontend (on behalf of website visitors) | `/api/v1/public/**` | Header `X-Public-Key` (shared secret), plus `X-Client-IP` (the visitor's IP, trusted only when the key is valid) |
| Staff via the Node admin pages (or any API client) | `/api/v1/admin/**`, `/api/v1/auth/me` | Header `Authorization: Bearer <JWT>` with role `ADMIN` or `STAFF` |
| Administrators only | `POST /api/v1/admin/users` | JWT with role `ADMIN` |
| Anyone | `POST /api/v1/auth/login` | none (rate limited) |

Browsers never call this API directly. CORS is therefore not enabled. Anything not listed below is denied.

## 2. Rate limits (per client IP, in memory)

| Scope | Limit |
|---|---|
| `POST /auth/login` | 10 per 15 minutes |
| Public `POST` | 20 per hour |
| Public `GET` | 60 per hour |

Exceeding a limit returns `429`. Counters reset on restart; use a shared store (Redis) if you run several API instances.

## 3. Errors

Every error uses the same body:

```json
{
  "timestamp": "2026-11-20T18:04:11Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "fieldErrors": { "phone": "Enter a valid Kenyan phone number" }
}
```

| Status | Meaning |
|---|---|
| 400 | Validation failed (`fieldErrors` filled in) or malformed JSON |
| 401 | Missing or invalid `X-Public-Key` / JWT, or bad login |
| 403 | Authenticated but not allowed (e.g. STAFF creating users) |
| 404 | Not found (public tracking also returns 404 when the phone does not match) |
| 409 | Invalid status transition, or duplicate (e.g. staff email already exists) |
| 429 | Rate limit exceeded |

## 4. Reference values

| Field | Allowed values |
|---|---|
| `division` | `PROPERTY_MANAGEMENT`, `FACILITIES`, `CONSTRUCTION` |
| `clientType` | `LANDLORD`, `DEVELOPER`, `BUSINESS`, `OTHER` |
| `propertyType` | `RESIDENTIAL`, `COMMERCIAL`, `MIXED`, `LAND` |
| `budgetRange` | `UNDER_500K`, `FROM_500K_TO_2M`, `FROM_2M_TO_10M`, `FROM_10M_TO_50M`, `OVER_50M`, `NOT_SURE` |
| `requesterRole` | `TENANT`, `LANDLORD`, `CARETAKER`, `OTHER` |
| `category` | `PLUMBING`, `ELECTRICAL`, `CARPENTRY`, `PAINTING`, `SECURITY`, `CLEANING`, `LIFT_GENERATOR`, `STRUCTURAL`, `OTHER` |
| `urgency` | `EMERGENCY`, `HIGH`, `ROUTINE` |
| `role` | `ADMIN`, `STAFF` |

Phone numbers: Kenyan mobiles in the forms `0712345678`, `+254712345678`, `254 712 345 678` (also `01xx`). They are stored as `+254XXXXXXXXX`.

### Status flows (enforced by the API)

Quote requests (leads):

```
NEW -> CONTACTED | LOST
CONTACTED -> SITE_VISIT | QUOTED | LOST
SITE_VISIT -> QUOTED | LOST
QUOTED -> WON | LOST
LOST -> CONTACTED
WON is final
```

Service requests:

```
RECEIVED -> TRIAGED | CANCELLED
TRIAGED -> ASSIGNED | CANCELLED
ASSIGNED -> IN_PROGRESS | CANCELLED
IN_PROGRESS -> COMPLETED | CANCELLED
COMPLETED, CANCELLED are final
```

Assigning a `RECEIVED` or `TRIAGED` service request moves it to `ASSIGNED` automatically. Every change is written to an append-only history (who, when, from, to, note).

## 5. Public endpoints

Header on all of these: `X-Public-Key: <PUBLIC_API_KEY>` and `X-Client-IP: <visitor ip>`.

### POST `/api/v1/public/leads` — submit a quote request

Request:

```json
{
  "fullName": "Jane Wanjiru",
  "email": "jane@example.com",
  "phone": "0712 345 678",
  "clientType": "LANDLORD",
  "division": "FACILITIES",
  "serviceType": "Plumbing",
  "propertyType": "RESIDENTIAL",
  "location": "Kilimani, Nairobi",
  "budgetRange": "FROM_500K_TO_2M",
  "message": "Twelve-unit block, recurring leaks.",
  "consent": true,
  "website": ""
}
```

Required: `fullName`, `phone`, `clientType`, `division`, `location`, `consent` (must be `true`). `website` is a honeypot: leave it empty. If a bot fills it, the API returns a normal-looking 201 but stores nothing.

Response `201`:

```json
{ "reference": "QT-2026-K7M2PA", "message": "Thank you. We will contact you shortly." }
```

### POST `/api/v1/public/requests` — report a repair

Request:

```json
{
  "requesterName": "Tom Otieno",
  "phone": "0700000000",
  "email": null,
  "requesterRole": "TENANT",
  "propertyName": "Sunrise Apartments",
  "unitNumber": "4B",
  "location": "Ruaka",
  "category": "PLUMBING",
  "urgency": "HIGH",
  "description": "Kitchen pipe is leaking under the sink.",
  "consent": true,
  "website": ""
}
```

Required: `requesterName`, `phone`, `requesterRole`, `propertyName`, `location`, `category`, `urgency`, `description` (10 to 2000 characters), `consent`.

Response `201`: `{ "reference": "SR-2026-Q4X9TD", "message": "..." }`

### GET `/api/v1/public/requests/{reference}?phone=0700000000` — track a repair

Returns only non-sensitive fields, and only when the phone matches the one used on the request. Otherwise `404`.

```json
{
  "reference": "SR-2026-Q4X9TD",
  "status": "ASSIGNED",
  "category": "PLUMBING",
  "urgency": "HIGH",
  "propertyName": "Sunrise Apartments",
  "createdAt": "2026-11-20T08:11:02Z",
  "updatedAt": "2026-11-20T09:30:45Z"
}
```

## 6. Authentication

### POST `/api/v1/auth/login`

```json
{ "email": "admin@kezara.co.ke", "password": "..." }
```

Response `200`:

```json
{ "token": "eyJhbGciOi...", "expiresAt": "2026-11-21T02:04:11Z", "fullName": "Kezara Admin", "role": "ADMIN" }
```

Wrong email or password both return `401` with the same message. Tokens last `JWT_TTL_MINUTES` (default 480).

### GET `/api/v1/auth/me`

Returns the signed-in user: `{ "id": 1, "fullName": "...", "email": "...", "role": "ADMIN", "active": true }`. Deactivated users are rejected even if their token has not expired.

## 7. Admin endpoints

Header: `Authorization: Bearer <token>`.

### GET `/api/v1/admin/dashboard/summary`

```json
{
  "newLeads": 4,
  "leadsLast7Days": 11,
  "openRequests": 7,
  "emergencyOpen": 1,
  "leadsByStatus": { "NEW": 4, "CONTACTED": 3 },
  "requestsByStatus": { "RECEIVED": 2, "IN_PROGRESS": 5 }
}
```

### Quote requests

| Method and path | Purpose |
|---|---|
| `GET /api/v1/admin/leads?status=&division=&q=&page=0&size=20` | Paged list, newest first. `q` searches name, phone, email, reference. |
| `GET /api/v1/admin/leads/{id}` | `{ lead, history[], allowedNextStatuses[] }` |
| `PATCH /api/v1/admin/leads/{id}/status` | Body `{ "status": "CONTACTED", "note": "Called, site visit Friday" }`. `409` if the transition is not allowed. |
| `PATCH /api/v1/admin/leads/{id}/assignee` | Body `{ "userId": 3 }`, or `{ "userId": null }` to unassign. |

### Service requests

| Method and path | Purpose |
|---|---|
| `GET /api/v1/admin/requests?status=&urgency=&category=&q=&page=0&size=20` | Paged list. `q` searches name, phone, property, reference. |
| `GET /api/v1/admin/requests/{id}` | `{ request, history[], allowedNextStatuses[] }` |
| `PATCH /api/v1/admin/requests/{id}/status` | Same body as leads. |
| `PATCH /api/v1/admin/requests/{id}/assignee` | Same body as leads. |

Paged list shape:

```json
{ "items": [ ... ], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }
```

### Staff

| Method and path | Purpose |
|---|---|
| `GET /api/v1/admin/users` | All staff accounts (no password data is ever returned). |
| `POST /api/v1/admin/users` | **ADMIN only.** Body `{ "fullName", "email", "password" (10-72 chars), "role" }`. `409` if the email exists. |

## 8. Try it with curl

```bash
KEY=your-public-key

curl -s -X POST http://localhost:8080/api/v1/public/leads \
  -H "Content-Type: application/json" -H "X-Public-Key: $KEY" \
  -d '{"fullName":"Jane","phone":"0712345678","clientType":"LANDLORD","division":"FACILITIES","location":"Kilimani","consent":true}'

TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@kezara.co.ke","password":"your-password"}' | jq -r .token)

curl -s http://localhost:8080/api/v1/admin/leads -H "Authorization: Bearer $TOKEN"
```
