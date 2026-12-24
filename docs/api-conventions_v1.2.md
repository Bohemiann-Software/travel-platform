# Shahrud — API Conventions

**Version:** 1.2  
**Activity:** WBS-13.4 — API conventions and OpenAPI skeleton  
**Requirements:** FR-46, FR-60, FR-61  
**Related contracts:** [Glossary v1.5](glossary_v1.5.md), [ER Diagram v1.5](er/er-diagram_v1.5.md), [OpenAPI Specification](../openapi.yaml)

This revision updates the v1.1 conventions against `main` at `6d14962`. The static OpenAPI file
requires reconciliation with current controllers; use generated Swagger and the controllers to
verify an endpoint's current contract.

---

## 1. Purpose

This document defines the shared REST API conventions for all backend modules and frontend consumers in `travel-platform`. Every new endpoint must follow these rules so that all modules present a single, predictable HTTP and JSON contract.

---

## 2. Base URL & Path Conventions

- **Base path:** All REST endpoints live under `/api/v1`.
- **Resource naming:**
  - Use lowercase **plural nouns** for collections: `/api/v1/users`, `/api/v1/flights`, `/api/v1/hotels`, `/api/v1/bookings`, `/api/v1/trips`.
  - Use `kebab-case` if a multi-word path segment is required; never use `camelCase` or `snake_case` in URL paths.
  - Do not include trailing slashes.
- **Sub-resources & state actions:**
  - Nest child resources under their parent: `/api/v1/trips/{tripId}/days/{dayNumber}/items`.
  - Use `POST` on an action sub-resource for state transitions: `POST /api/v1/bookings/{id}/cancel`.
  - Use `PATCH` for partial or ordering updates: `PATCH /api/v1/trips/{tripId}/days/{dayNumber}/items/order`.
- **Admin namespace:** Admin-only management endpoints are grouped under `/api/v1/admin/**`.

---

## 3. JSON & Serialization Rules

- **Property naming:** `camelCase` for all JSON request/response fields and query parameters.
- **Null handling:** `ApiResponse` omits null envelope fields (`@JsonInclude(JsonInclude.Include.NON_NULL)`); inspect individual DTOs for their null handling.
- **Response envelope:** Most JSON endpoints return `ApiResponse<T>`:
  ```json
  {
    "success": true,
    "message": "Success",
    "data": { ... },
    "timestamp": "2026-12-13T10:15:30Z"
  }
  ```
  - `success`: `true` for 2xx responses, `false` for errors.
  - `message`: Short human-readable summary.
  - `data`: Payload on success; omitted on errors except validation errors (which return a `Map<String, String>` of field errors).
  - `timestamp`: UTC `Instant` serialized as ISO-8601 (`YYYY-MM-DDTHH:mm:ssZ`).
  - Exceptions include empty responses, the gateway callback redirect, webhook acknowledgements,
    security-filter responses and image downloads.
- **Dates & Times:**
  - **Calendar dates** (`checkIn`, `departureDate`, `startDate`, `dayDate`): ISO-8601 `YYYY-MM-DD` (`java.time.LocalDate`), no timezone.
  - **Wall-clock local times** (`startTime` on itinerary items): ISO-8601 `HH:mm:ss` (`java.time.LocalTime`).
  - **Airport local times** (`departingAtLocal`, `arrivingAtLocal`): `LocalDateTime` without offset, explicitly paired with the airport's IANA time zone.
  - **Instants** (`timestamp`, `expiresAt`, `cancelledAt`, `fetchedAt`, `departingAt`, `arrivingAt`, `freeCancellationUntil`): UTC `java.time.Instant`, serialized as ISO-8601 with `Z`.
- **Money & Currency:**
  - Monetary amounts use `BigDecimal` (`number` in JSON, 2 decimal places) paired with a 3-letter ISO-4217 `currency` string (e.g. `"EUR"`). The platform never converts currencies automatically.
- **Enums:**
  - Domain enum values are generally `UPPER_SNAKE_CASE`; see [Glossary v1.5 §4](glossary_v1.5.md) and the specific endpoint DTO.

**Booking prices and expiry:** for flight and hotel bookings the server reuses a matching recent
shown offer where available, otherwise retrieves a current provider offer. The returned booking
price can therefore differ from the submitted amount; the currency must match. The default
pending-payment window is one hour, shortened by an earlier future flight-offer expiry. The
returned `expiresAt` is the deadline to display, and window lengths are configurable.

---

## 4. Errors & HTTP Status Codes

`GlobalExceptionHandler` converts handled controller exceptions into `ApiResponse`. Security filters
and special gateway endpoints can return responses without that envelope:

| HTTP Status | Meaning | `data` payload | When used |
| :--- | :--- | :--- | :--- |
| `200 OK` | Success | Resource or list | Standard reads, updates, actions, deletes returning a message |
| `201 Created` | Resource created | Created resource | `POST` creating a user, booking, trip, or itinerary item |
| `202 Accepted` | Request accepted | May be empty | Admin refund retry requested; inspect payment state for its result |
| `204 No Content` | Success | None | Some delete operations |
| `303 See Other` | Redirect | None | Gateway callback redirects to the frontend |
| `400 Bad Request` | Invalid input | `null` (or field map) | `BadRequestException`, malformed JSON, type mismatch; `@Valid` / `BindException` returns `data: { "<field>": "<message>" }` |
| `401 Unauthorized` | Authentication failed | `null` | Missing/expired/invalid JWT or bad login credentials |
| `403 Forbidden` | Access denied | `null` | Authenticated caller lacks required role or resource ownership |
| `404 Not Found` | Resource missing | `null` | `ResourceNotFoundException` or expired provider offer |
| `409 Conflict` | State conflict | `null` | `InvalidBookingStateException`, `OptimisticLockingFailureException`, duplicate resource |
| `429 Too Many Requests` | Rate limited | `null` | `ProviderRateLimitException`; includes `Retry-After` header (seconds) when known |
| `500 Internal Server Error` | Unexpected error | `null` | Unhandled exceptions (stack traces are logged server-side, never returned) |
| `502 Bad Gateway` | Payment provider error | `null` | A payment gateway call failed |
| `503 Service Unavailable` | Upstream unavailable | `null` | `ProviderUnavailableException` when no fallback data is available |

---

## 5. Identifiers (IDs)

- **Internal database IDs:** typically `bigint` (`Long` in Java, `int64` in OpenAPI, `number` in TypeScript), matching [ER Diagram v1.5](er/er-diagram_v1.5.md). Uploaded picture names and package starting-option keys are string identifiers.
- **External provider IDs:** Opaque `string` (`externalId`, `offerId`) for Duffel flight offers and LiteAPI hotels.

---

## 6. Pagination, Filtering & Sorting

- Page indexes are zero-based where paging is offered. Parameters, limits, sorting values and
  response shapes vary by endpoint; consult its controller and generated Swagger rather than
  assuming every list accepts `size` or returns the same page structure.

---

## 7. Authentication, Roles & Access Control

- **Mechanism:** Stateless JWT Bearer authentication via `Authorization: Bearer <token>`.
- **Roles:** `USER` and `ADMIN` (serialized by Spring Security as `ROLE_USER` and `ROLE_ADMIN`).
- **Access tiers:**
  - **Public (`permitAll`):** registration, login and password-reset actions, health, flight and hotel searches, gateway callback and webhook, Swagger, and GET requests for packages, reviews, landing slides and uploads.
  - **Authenticated (`USER` or `ADMIN`):** Other endpoints, including `/api/v1/auth/me`, bookings, trips and user profile. Resource ownership is enforced in the service layer.
  - **Admin-only:** Endpoints under `/api/v1/admin/**` must be guarded with `@PreAuthorize("hasRole('ADMIN')")`.

---

## 8. OpenAPI / Swagger Maintenance

- Every controller must be annotated with `@Tag` and `@Operation` (using `springdoc-openapi`).
- Runtime Swagger UI is served at `/swagger-ui.html` and raw OpenAPI JSON at `/v3/api-docs`.
- [openapi.yaml](../openapi.yaml) at the repository root is a static contract that currently needs
  reconciliation with the controllers. Update it when endpoints or DTOs change; do not assume it
  already covers every endpoint.
