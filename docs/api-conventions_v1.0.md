# Travel Platform — API Conventions

**Version:** 1.0  
**Activity:** WBS-13.4 — API conventions and OpenAPI skeleton  
**Requirements:** FR-46, FR-60, FR-61  
**Related contracts:** [Glossary v1.2](glossary_v1.2.md), [ER Diagram v1.3](er/er-diagram_v1.3.md), [OpenAPI Specification](../openapi.yaml)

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
- **Null handling:** `null` fields are omitted from JSON responses (`@JsonInclude(JsonInclude.Include.NON_NULL)` on `ApiResponse`).
- **Response envelope:** Every controller returns `ApiResponse<T>`:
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
- **Dates & Times:**
  - **Calendar dates** (`checkIn`, `departureDate`, `startDate`, `dayDate`): ISO-8601 `YYYY-MM-DD` (`java.time.LocalDate`), no timezone.
  - **Wall-clock local times** (`startTime` on itinerary items): ISO-8601 `HH:mm:ss` (`java.time.LocalTime`).
  - **Airport local times** (`departingAtLocal`, `arrivingAtLocal`): `LocalDateTime` without offset, explicitly paired with the airport's IANA time zone.
  - **Instants** (`timestamp`, `expiresAt`, `cancelledAt`, `fetchedAt`, `departingAt`, `arrivingAt`, `freeCancellationUntil`): UTC `java.time.Instant`, serialized as ISO-8601 with `Z`.
- **Money & Currency:**
  - Monetary amounts use `BigDecimal` (`number` in JSON, 2 decimal places) paired with a 3-letter ISO-4217 `currency` string (e.g. `"EUR"`). The platform never converts currencies automatically.
- **Enums:**
  - All enum values are `UPPER_SNAKE_CASE` and must match [Glossary v1.2 §4](glossary_v1.2.md) (e.g. `BookingStatus`, `PaymentStatus`, `ReviewStatus`, `BookingItemType`, `ItineraryItemType`, `TravelStyle`, `AmenityCode`).

---

## 4. Errors & HTTP Status Codes

All exceptions are intercepted by `GlobalExceptionHandler` and converted into `ApiResponse`:

| HTTP Status | Meaning | `data` payload | When used |
| :--- | :--- | :--- | :--- |
| `200 OK` | Success | Resource or list | Standard reads, updates, actions, deletes returning a message |
| `201 Created` | Resource created | Created resource | `POST` creating a user, booking, trip, or itinerary item |
| `400 Bad Request` | Invalid input | `null` (or field map) | `BadRequestException`, malformed JSON, type mismatch; `@Valid` / `BindException` returns `data: { "<field>": "<message>" }` |
| `401 Unauthorized` | Authentication failed | `null` | Missing/expired/invalid JWT or bad login credentials |
| `403 Forbidden` | Access denied | `null` | Authenticated caller lacks required role or resource ownership |
| `404 Not Found` | Resource missing | `null` | `ResourceNotFoundException` or expired provider offer |
| `409 Conflict` | State conflict | `null` | `InvalidBookingStateException`, `OptimisticLockingFailureException`, duplicate resource |
| `429 Too Many Requests` | Rate limited | `null` | `ProviderRateLimitException`; includes `Retry-After` header (seconds) when known |
| `500 Internal Server Error` | Unexpected error | `null` | Unhandled exceptions (stack traces are logged server-side, never returned) |
| `503 Service Unavailable` | Upstream unavailable | `null` | `ProviderUnavailableException` when no fallback data is available |

---

## 5. Identifiers (IDs)

- **Internal database IDs:** `bigint` (`Long` in Java, `int64` in OpenAPI, `number` in TypeScript), matching [ER Diagram v1.3](er/er-diagram_v1.3.md).
- **External provider IDs:** Opaque `string` (`externalId`, `offerId`) for Duffel flight offers and LiteAPI hotels.

---

## 6. Pagination, Filtering & Sorting

- **Query parameters:**
  - `page`: 0-based page index (`integer`, default `0`, min `0`).
  - `size`: Page size (`integer`, default `20`, min `1`, max `50`).
  - `sort`: Domain-specific sort enum (e.g. `PRICE_ASC`, `DURATION_ASC`, `RATING_DESC`).
- **Paginated response fields:**
  - `content`: Array of items for the current page.
  - `page`: Current 0-based page index.
  - `size`: Requested page size.
  - `totalElements`: Total matching items across all pages.
  - `totalPages`: Total number of pages.
  - Search endpoints may include domain metadata alongside these fields (e.g. `nights`, `fallbackData`, `highlights`, `facets`).

---

## 7. Authentication, Roles & Access Control

- **Mechanism:** Stateless JWT Bearer authentication via `Authorization: Bearer <token>`.
- **Roles:** `USER` and `ADMIN` (serialized by Spring Security as `ROLE_USER` and `ROLE_ADMIN`).
- **Access tiers:**
  - **Public (`permitAll`):** `/api/v1/auth/**`, `/api/v1/health`, `/api/v1/hotels/**`, `/api/v1/flights/**`, `/swagger-ui/**`, `/v3/api-docs/**`.
  - **Authenticated (`USER` or `ADMIN`):** All other endpoints (e.g. `/api/v1/bookings/**`, `/api/v1/trips/**`, `/api/v1/users/**`). Resource ownership is enforced in the service layer.
  - **Admin-only:** Endpoints under `/api/v1/admin/**` must be guarded with `@PreAuthorize("hasRole('ADMIN')")`.

---

## 8. OpenAPI / Swagger Maintenance

- Every controller must be annotated with `@Tag` and `@Operation` (using `springdoc-openapi`).
- Runtime Swagger UI is served at `/swagger-ui.html` and raw OpenAPI JSON at `/v3/api-docs`.
- [openapi.yaml](../openapi.yaml) at the repository root is the shared contract for frontend type generation and API reviews; update it whenever endpoints or DTOs change.
