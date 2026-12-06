# Software Engineering — Software Design Report

| Field | Details |
| :-- | :-- |
| **Course** | BLG 411E — Software Engineering |
| **Report name** | Software Design Report |
| **Project title** | Travel and Tourism Planning & Booking Platform |
| **Group name** | Bohemian Software |
| **Group members** | Murat Toprak — 150230010, Mehmet Berkay Balcı — 150230090, İnci Ganbarlı — 912600268, Cumali Sarı — 150230038, Anıl Tevek — 110190202, Deniz Sipahi — 150230006 |
| **Instructor** | Tolga Ovatman |
| **WBS activity** | WBS-14.4 — Software Design Report (compiled by İnci Ganbarlı) |
| **Submission deadline** | 2026-12-07 |
| **Document version** | 0.9 (draft for team review) |
| **Date** | 2026-11-29 |

> **Status of this draft.** Sections 3 to 9 are written from the frozen contracts (glossary v1.2,
> ER diagram v1.3, requirements specification v1.1, travel API research v1.0, UI design v1.0) and
> from the code that is in `main` or in an open pull request. The places where a module owner still
> has to confirm or add content are marked **[input: name]** and collected in section 12.
> Deadline for those inputs: **2026-12-02**, so that v1.0 can be submitted on 2026-12-07.

> **How to review this report.** Read section 2 (architecture) and section 9 (traceability) first:
> they are the two pages that can be checked against the code and the requirement list in one
> sitting. Sections 3 to 8 are the module chapters, one owner each; section 3.5 keeps one
> subsection per module, so a reviewer can see whose text is still missing. Every screen reference
> in section 9 is a file in `docs/ui/flow/`; this report does not carry a second diagram set.

---

## Document changelog

| Version | Date | Change |
| :-- | :-- | :-- |
| 0.9 | 2026-11-29 | First complete draft: architecture, class, data, API, sequence, deployment and traceability sections. |
| 0.9.1 | 2026-11-30 | Migration section updated to the team naming rule and to the migrations that exist on the branches today; the missing `activities` table recorded as an integration risk. |
| 0.9.2 | 2026-11-30 | Requirements Analysis Report added as a reference; the requirement numbering conflict between the two requirement documents recorded as an open item. |
| 0.9.3 | 2026-12-01 | Numbering conflict decided: the Requirements Analysis Report is the single list, so every requirement id in this report was re-mapped to it (49 ids across the traceability table and the module sections). The hotel screens follow the team design flow, which is now in `docs/ui/flow`. |
| 0.9.4 | 2026-12-01 | Section 3.5 split into one empty subsection per module, each with the six headings its owner has to fill and the UI screen it has to serve, so the inputs due on 2026-12-02 arrive in the same shape and no two people edit the same lines. |
| 0.9.5 | 2026-12-01 | Sections 2.4 and 3.6 brought in step with the shell built to the design flow: two frames rather than one (the admin branch renders in AdminLayout, beside AppLayout), the four components the flow added, and the rule that a page with no endpoint yet names its owner instead of showing invented rows. |
| 0.9.6 | 2026-12-01 | New section 3.7 writes down the shared provider abstraction asked for by open item 2, as the five rules the hotels module already runs on, with what is generic and what stays per module. The open item now waits only on the flights module adopting it. |
| 0.9.7 | 2026-12-01 | Section 4.2 records what a sweep of all eighteen branches found: the five migrations that exist, and the three merge-order facts that follow from them, including that a later-arriving V2 fails Flyway validation on a database that already ran a timestamped migration. |
| 0.9.8 | 2026-12-01 | Section 3.3 records the descriptive-content capability added to the hotels module, which closes three of the gaps the design flow screens recorded: why it is a separate call, why it is cached on its own key, why its failure never fails the page, and why the provider HTML is stripped at the gateway. |
| 0.9.9 | 2026-12-01 | The Requirements Analysis Report merged to `main`, so it is no longer cited as a draft. Open item 8 updated: `main` now carries three requirement documents side by side, which makes deleting the superseded ones urgent rather than tidy. |
| 0.9.10 | 2026-12-04 | Traceability now names the design-flow screen for each requirement instead of a separate wireframe set, so the report and `docs/ui/flow` cannot drift apart. The migration table names the hotels branch rather than a pull-request number, which changes when the branch is re-opened in smaller parts. |

## References

| Ref | Document | Version |
| :-- | :-- | :-- |
| R1 | Project Plan | v1.1 |
| R2 | Project Charter | v1.1 |
| R3 | Requirements Specification (`docs/requirements-spec-v1.1.md`) — superseded by R9 for requirement ids; still on `main`, see open item 8 | v1.1 |
| R4 | Glossary (`docs/glossary_v1.2.md`) | v1.2 |
| R5 | ER Diagram (`docs/er/er-diagram_v1.3.md`) | v1.3 |
| R6 | Travel API Research (`docs/WBS-2.1-Travel_API Research/travel-api-research_v1.0.md`) | v1.0 |
| R7 | UI Design (`docs/ui/ui-design_v1.0.md`) | v1.0 |
| R8 | Backend architecture rules (`.agents/rules/backend_architecture.md`) | — |
| R9 | **Requirements Analysis Report** (`docs/RequirementsAnalysis.md`): the single requirement list (58 requirements), the use cases, the data flow diagrams and illustrative UI sketches | merged to `main` 2026-12-01 |

---

## 1. Introduction

### 1.1 Purpose

This report describes **how** the platform specified in R3 is built: its architecture, its classes,
its database and API contracts, the behaviour of its main flows, and how it is deployed. It is the
bridge between the requirements (what) and the code (the implementation), and it is the document a
new team member or the course assistant should be able to read on its own.

### 1.2 Scope

The design covers the eleven feature modules and four shared deliverables of R1: accounts and
authentication, flights, hotels, packages, itinerary planner, booking, payment, administration,
recommendation, email notifications, reviews, plus the frontend shell, the database schema, the
platform/CI-CD and the documentation.

Out of scope (R3 section 3.5, R4 section 8): real money transactions, mobile applications,
multi-currency conversion, multi-tenancy, hotel content management for third parties, and
replicated or highly available infrastructure.

### 1.3 Design drivers

| # | Driver | Consequence in the design |
| :-- | :-- | :-- |
| D1 | Six developers, one module each, ten hours per week | Layered monolith with module-sized vertical slices instead of microservices; shared contracts frozen first (glossary, ER, API conventions, UI design) |
| D2 | External providers are sandboxes with rate limits (R6) | Every external call sits behind a provider interface with a mock implementation; CI and tests always use the mocks |
| D3 | Prices and offers are short-lived | A booking stores a price snapshot; offer identifiers are never persisted for later reuse |
| D4 | No card data may reach our servers | Hosted checkout; the booking is confirmed only by the gateway webhook |
| D5 | One VM, no replication (risk R-03) | Stateless backend, schema from Flyway migrations, scheduled database dumps |
| D6 | The course grades documentation and tests | Test-first module development; glossary values are the single vocabulary in code, API and UI |

---

## 2. Architecture overview

### 2.1 Context view

```mermaid
flowchart LR
    traveller([Traveller<br/>guest or registered])
    admin([Administrator<br/>agency staff])
    system[["Travel Platform<br/>(web application)"]]
    duffel[(Duffel<br/>flight offers, test mode)]
    liteapi[(LiteAPI / Nuitée<br/>hotel offers, sandbox)]
    gateway[(iyzico<br/>hosted checkout, sandbox)]
    mail[(SMTP / Mailpit<br/>outgoing email)]

    traveller -->|searches, books, reviews| system
    admin -->|manages offerings, moderates| system
    system -->|flight search| duffel
    system -->|hotel search and rates| liteapi
    system -->|checkout session, webhook| gateway
    system -->|account, booking, payment mail| mail
```

### 2.2 Container view

The frontend and the backend are two independently deployed cloud services with separate CI/CD
pipelines (R1 section 1.1); the database runs as a container next to the backend.

```mermaid
flowchart TB
    subgraph client[Browser]
        spa["React SPA (Vite build)<br/>static hosting"]
    end
    subgraph vm[Cloud VM - docker compose]
        api["Spring Boot 3.3 REST API<br/>Java 17, port 8080"]
        db[("PostgreSQL 16<br/>schema from Flyway")]
        mailpit["Mailpit (dev only)<br/>SMTP sink"]
    end
    providers[(External providers<br/>Duffel, LiteAPI, iyzico)]

    spa -->|"HTTPS, JSON, Bearer JWT<br/>/api/v1/**"| api
    api -->|JDBC| db
    api -->|SMTP| mailpit
    api -->|HTTPS| providers
    providers -->|"webhook POST /payments/webhook"| api
```

| Container | Technology | Responsibility |
| :-- | :-- | :-- |
| React SPA | React 19, TypeScript, Vite 8, React Router 7 | All user interface; holds no business rules, only presentation and input validation |
| REST API | Spring Boot 3.3.4, Java 17, Spring Security, Spring Data JPA, springdoc-openapi | All business rules, authorization, persistence, provider integration, scheduled state transitions, email |
| Database | PostgreSQL 16 (H2 in the `test` profile) | Single source of truth for accounts, catalogue, bookings, payments, reviews, itineraries |
| Mail sink | Mailpit (dev), SMTP provider (prod) | Captures or sends notification email |

### 2.3 Backend component view

Layer rules come from R8 and are enforced in review: the flow is strictly
`Controller → Service → Repository → Database`, no layer skips or calls upwards, and JPA entities
never leave the service layer.

```mermaid
flowchart TB
    subgraph web[web layer]
        c1[AuthController]
        c2[UserController]
        c3[HotelController]
        c4[FlightController]
        c5[PackageController]
        c6[BookingController]
        c7[PaymentController]
        c8[AdminController]
        c9[ReviewController]
        c10[ItineraryController]
        c11[RecommendationController]
        c12[HealthController]
    end
    subgraph cross[cross-cutting]
        f1[JwtAuthenticationFilter]
        e1[GlobalExceptionHandler]
        a1[LoggingAspect]
        env["ApiResponse envelope"]
    end
    subgraph svc[service layer]
        s1["AuthService / UserService"]
        s2[HotelService]
        s3[FlightService]
        s4["PackageService / ItineraryService"]
        s5["BookingService + BookingTransitioner + BookingScheduler"]
        s6[PaymentService]
        s7[ReviewService]
        s8["AdminService / StatisticsService"]
        s9[RecommendationService]
        s10[NotificationService]
    end
    subgraph gw[provider adapters]
        g1["HotelProvider: LiteApi / Mock"]
        g2["FlightProvider: Duffel / Mock"]
        g3["PaymentGateway: Iyzico / Mock"]
        g4[MailSender]
    end
    subgraph repo[repository layer]
        r1[("Spring Data JPA repositories")]
    end

    web --> svc --> repo
    svc --> gw
    f1 -.-> web
    e1 -.-> web
    a1 -.-> svc
```

### 2.4 Frontend architecture

```mermaid
flowchart TB
    main["main.tsx"] --> app["App.tsx"]
    app --> auth["AuthProvider<br/>token + user + roles"]
    app --> toast[ToastProvider]
    app --> router["router.tsx<br/>route map"]
    router --> layout["AppLayout<br/>skip link, navbar, main, footer"]
    router --> admin["AdminLayout<br/>dark rail, own skip link and main"]
    layout --> pages["module pages"]
    admin --> adminPages["admin pages"]
    adminPages --> comps
    pages --> comps["shared component library<br/>layout / form / data"]
    pages --> hook["useAsync<br/>loading, error, data"]
    hook --> client["api/client.ts"]
    client --> types["api/types.ts<br/>glossary values"]
    comps --> tokens["styles/tokens.css<br/>approved theme"]
    guard1["ProtectedRoute"] -.-> router
    guard2["RoleRoute role=ADMIN"] -.-> router
```

Rules that keep eight frontend activities consistent (R7 section 3, `frontend/README.md`):

- `api/client.ts` is the only place that calls `fetch`. It attaches the JWT, unwraps the
  `ApiResponse<T>` envelope, converts a 400 validation map into `ApiError.fieldErrors` and clears
  the session once on 401.
- Status values, item types and amenity codes live in `api/types.ts`, mirroring R4 section 4.
- One component owns each cross-module decision: `StatusBadge` (status colour), `PriceTag`
  (currency is never converted), `RatingSummary` (our average versus the provider rating),
  `ResultList` (loading / error / empty / data), `ConfirmDialog` (no `window.confirm`).
- Every route exists in `router.tsx` from the start; an unimplemented page renders a
  `ModulePlaceholder` naming its WBS activity, its owner and the screen in `docs/ui/flow/` it has
  to look like, so the brief for a page is one file name long.
- **Two frames, not one.** The team design flow gives the admin its own screen rather than a page
  inside the traveller site, so the `/admin` branch renders inside `AdminLayout`, which sits beside
  `AppLayout` in the route map and brings its own skip link and `main`. Everything below the frame
  — the component library, the client, the tokens — is shared by both.
- **No invented data.** Where a screen of the flow needs an endpoint that does not exist yet, the
  page renders the panel in its right place and names the activity and the owner that will fill it,
  rather than showing sample rows. A gap stays visible instead of looking finished.

### 2.5 Technology stack

| Concern | Choice | Version | Note |
| :-- | :-- | :-- | :-- |
| Backend runtime | Java | 17 | `backend/pom.xml` |
| Backend framework | Spring Boot | 3.3.4 | web, validation, data-jpa, aop, security |
| Auth | JJWT (HS256) | 0.12.x | stateless token, 24 h expiry |
| API docs | springdoc-openapi | 2.x | `/swagger-ui.html`, `/v3/api-docs` |
| Migrations | Flyway | bundled | `V<n>__<description>.sql`, `ddl-auto: validate` |
| Database | PostgreSQL / H2 | 16 / in-memory | H2 only in the `test` profile |
| Frontend | React + TypeScript + Vite | 19 / 6 / 8 | React Router 7 |
| Frontend tests | Vitest + Testing Library | 5 / 16 | jsdom environment |
| Backend tests | JUnit 5, Mockito, Spring Security Test | — | test-first per R1 |
| CI | GitHub Actions | — | separate backend and frontend workflows |
| Containers | Docker Compose | — | postgres, mailpit, optional backend |

### 2.6 Architectural decisions

| ID | Decision | Alternative rejected | Reason |
| :-- | :-- | :-- | :-- |
| AD-01 | Layered monolith, one module per member | Microservices | Six part-time developers; a monolith keeps one build, one deployment and one database transaction boundary |
| AD-02 | Separate SPA deployment | Server-side rendered templates | R1 requires two independently deployable services with separate pipelines |
| AD-03 | DTOs only at the boundary; entities never leave the service layer | Returning entities | Prevents accidental exposure of password hashes and lazy-loading surprises (R8) |
| AD-04 | One `ApiResponse<T>` envelope for every response | Bare payloads plus problem+json | One client-side unwrapping path; consistent error messages |
| AD-05 | Provider interfaces with mock implementations selected by environment variable | Direct provider SDK calls | Sandboxes are rate-limited and may be down (risk R-08); CI must be deterministic |
| AD-06 | Price snapshot stored on the booking | Re-pricing at payment time | Offers expire in 30 minutes (Duffel) and rates are short-lived (LiteAPI); the user must pay the price they saw |
| AD-07 | Hosted checkout, confirmation only by webhook | Card form on our pages | Card data must never reach our servers; the webhook is the only trustworthy result |
| AD-08 | Stateless JWT, no server session | Session cookies | Enables horizontal scaling and keeps the SPA and API independent |
| AD-09 | Schema owned by Flyway, Hibernate set to `validate` | `ddl-auto: update` | The frozen ER diagram stays the contract; drift fails the build |
| AD-10 | Hotels are stored locally on first booking, review or package use, keyed by `(source, external_id)` | Mirroring the whole provider catalogue | Keeps our database small and avoids stale content (R5 decision 2) |
| AD-11 | Each price is shown in the currency the provider returned | Converting everything to one currency | No exchange-rate source is in scope; converting would invent prices (R6 section 7) |

---

## 3. Class design

### 3.1 Package structure (backend)

```
backend/src/main/java/com/travelplatform/
├── aspect/          cross-cutting logging
├── config/          security, JWT, JPA, OpenAPI, scheduling, properties
├── controller/       REST endpoints (thin)
├── dto/request|response/  boundary models, ApiResponse envelope
├── entity/           JPA entities (+ entity/common/BaseEntity)
├── exception/        domain exceptions + GlobalExceptionHandler
├── mapper/           entity to DTO mappers
├── repository/       Spring Data JPA interfaces
└── service/          business services (+ service/gateway for provider adapters)
```

`BaseEntity` gives every entity `id`, `createdAt` and `updatedAt` through JPA auditing
(`JpaConfig`), so no entity declares those columns itself.

### 3.2 Accounts and authentication (WBS-1.1, implemented in `main`)

```mermaid
classDiagram
    class BaseEntity {
        +Long id
        +LocalDateTime createdAt
        +LocalDateTime updatedAt
    }
    class User {
        +String email
        +String password
        +String firstName
        +String lastName
        +String phoneNumber
        +boolean active
        +Set~Role~ roles
    }
    class Role {
        +RoleType name
    }
    class RoleType {
        <<enumeration>>
        ROLE_USER
        ROLE_ADMIN
    }
    class AuthService {
        +AuthResponse register(RegisterRequest)
        +AuthResponse login(LoginRequest)
    }
    class UserService {
        +UserResponse getUserById(Long)
        +UserResponse getUserByEmail(String)
        +List~UserResponse~ getAllUsers()
    }
    class JwtUtils {
        +String generateToken(String, List~String~)
        +String getEmailFromToken(String)
        +List~String~ getRolesFromToken(String)
        +boolean validateToken(String)
    }
    class JwtAuthenticationFilter
    class UserMapper
    class UserRepository
    class RoleRepository

    BaseEntity <|-- User
    BaseEntity <|-- Role
    User "*" -- "*" Role
    Role --> RoleType
    AuthService --> UserRepository
    AuthService --> RoleRepository
    AuthService --> JwtUtils
    AuthService --> UserMapper
    UserService --> UserRepository
    UserService --> UserMapper
    JwtAuthenticationFilter --> JwtUtils
```

Design notes:

- Passwords are stored as BCrypt hashes; `UserResponse` has no password field at all, so a hash
  cannot leak through a controller.
- Roles are persisted with the Spring Security prefix (`ROLE_USER`, `ROLE_ADMIN`) and seeded by the
  first migration. The UI compares them through a helper, never by string equality, because the
  glossary names them `USER` and `ADMIN`.
- `JwtAuthenticationFilter` runs before `UsernamePasswordAuthenticationFilter` and populates the
  security context from the token; no server-side session is created.
- **[input: Murat]** password reset (FR-04) classes, the token entity and `GET /auth/me`.

### 3.3 Hotels module (WBS-3.1 / WBS-3.2, design for implementation)

The hotels module is the reference example of how a module is built: a provider interface with a
real and a mock implementation, a service that normalizes and filters, and thin controllers.

```mermaid
classDiagram
    class HotelController {
        +search(HotelSearchRequest) ApiResponse~HotelSearchResponse~
        +getById(Long) ApiResponse~HotelDetailResponse~
    }
    class HotelService {
        +HotelSearchResponse search(HotelSearchRequest)
        +HotelDetailResponse getDetail(Long, LocalDate, LocalDate, int)
        -List~HotelOffer~ applyFilters(List~HotelOffer~, HotelSearchRequest)
        -void assignPriceLevels(List~HotelOffer~)
        -Hotel persistOnFirstUse(HotelOffer)
    }
    class HotelProvider {
        <<interface>>
        +List~HotelOffer~ searchByCity(HotelSearchQuery)
        +List~HotelOffer~ findRoomOffers(String externalId, HotelSearchQuery)
        +Map~String,Set~ amenityCodesFor(Collection~String~)
        +Optional~HotelContent~ contentFor(String externalId)
    }
    class HotelContent {
        +String description
        +List~HotelImage~ images
        +List~Landmark~ landmarks
    }
    class LiteApiHotelProvider {
        -RestClient client
        -String apiKey
        +List~HotelOffer~ searchByCity(HotelSearchQuery)
    }
    class MockHotelProvider {
        -List~HotelOffer~ seeded
    }
    class AmenityMapper {
        +Set~AmenityCode~ fromProviderCodes(List~Integer~)
    }
    class Hotel {
        +String source
        +String externalId
        +String name
        +String city
        +String country
        +Short stars
        +Short priceLevel
        +String mainPhotoUrl
        +String thumbnailUrl
        +Set~Amenity~ amenities
    }
    class Amenity {
        +String code
        +String name
    }
    class HotelRepository {
        +Optional~Hotel~ findBySourceAndExternalId(String, String)
    }

    HotelController --> HotelService
    HotelService --> HotelProvider
    HotelService --> HotelRepository
    HotelService --> AmenityMapper
    HotelProvider <|.. LiteApiHotelProvider
    HotelProvider <|.. MockHotelProvider
    Hotel "*" -- "*" Amenity
```

Design notes:

1. `HotelProvider` is one of the few justified interfaces (R8): there are several implementations,
   chosen by `HOTEL_PROVIDER=liteapi|mock`. Tests and CI always use `MockHotelProvider`, seeded from
   the captured sample responses in `docs/WBS-2.1-Travel_API Research/samples/`.
2. The provider returns `HotelOffer`, a normalized record (hotel identity, photo URLs, stars,
   provider rating, one room offer with board type, cancellation policy, total price and currency).
   The normalized model is agreed with the flights module so that both share `Money`, `OfferId` and
   cancellation types. **[input: Berkay — WBS-2.2 shared client]**
3. Filtering, sorting and comparison happen in the service, not in the provider and not in the
   controller: price range, our own rating, star rating, amenity codes and board type (FR-11).
3a. **Descriptive content is a second optional capability.** `contentFor` returns the hotel's
   description, its photographs and the landmarks near it, from a third provider endpoint
   (`GET /data/hotel`) that is static: it does not depend on the stay. Three consequences follow,
   and they are the reason it is not simply more fields on `HotelOffer`:
   - it is called only on the detail path, so a search stays two calls;
   - it is cached under the hotel id rather than the search key, so changing the dates on the
     detail page does not fetch it again;
   - a failure is treated as "no content", not as a failed request. The rooms are the page and the
     gallery is decoration, so the detail is still served one section lighter. This is the same
     default-method shape as `amenityCodesFor` (section 3.7, rule 5): a provider without
     descriptive content is still a valid provider.

   The provider writes its description as HTML. It is third-party text, so it is reduced to plain
   paragraphs at the gateway: the frontend never renders someone else's markup, and a page cannot
   be changed by whatever a hotel puts into its own profile.
4. `priceLevel` follows ER decision 20 applied to the nightly price: with *n* hotels in the result
   set and *c* hotels cheaper per night, the level is `1 + floor(5 × c / n)`, so hotel and package
   price levels mean the same thing to the user.
5. A hotel row is written only on first booking, review or package use, keyed by
   `(source, external_id)` (AD-10); `main_photo_url` and `thumbnail_url` come from the provider
   (R7 section 6).
6. LiteAPI allows 5 requests per second in the sandbox: identical city-and-date searches are cached
   for 5 minutes and a 429 is retried with exponential backoff. A provider failure returns a clear
   error plus the seeded fallback data (FR-13), it never crashes the request.

### 3.4 Booking and payment (WBS-6.1 implemented on `feat/backend/d-06-booking-api`, WBS-7.2 planned)

```mermaid
classDiagram
    class BookingController {
        +create(CreateBookingRequest)
        +getById(Long)
        +list()
        +cancel(Long)
    }
    class BookingService {
        +BookingResponse create(CreateBookingRequest)
        +BookingResponse getById(Long)
        +List~BookingResponse~ listForCurrentUser()
        +BookingResponse cancel(Long)
        +void confirm(Long)
        +int expireOverdue()
        +int completeFinished()
    }
    class BookingTransitioner {
        +Booking transition(Booking, BookingStatus)
    }
    class BookingScheduler {
        +void run()
    }
    class BookingNumberGenerator {
        +String next()
    }
    class Booking {
        +String bookingNumber
        +Long userId
        +BookingItemType itemType
        +Long hotelId
        +Long packageId
        +String externalOfferId
        +BookingStatus status
        +short travelerCount
        +LocalDate serviceStartDate
        +LocalDate serviceEndDate
        +BigDecimal totalAmount
        +String currency
        +Map snapshotDetails
        +Instant expiresAt
        +Instant cancelledAt
        +Integer version
    }
    class BookingStatus {
        <<enumeration>>
        PENDING_PAYMENT
        CONFIRMED
        COMPLETED
        CANCELLED
        EXPIRED
    }
    class CurrentUserProvider {
        <<interface>>
        +Long currentUserId()
    }

    BookingController --> BookingService
    BookingService --> BookingTransitioner
    BookingService --> BookingNumberGenerator
    BookingService --> CurrentUserProvider
    BookingService --> Booking
    BookingScheduler --> BookingService
    Booking --> BookingStatus
```

Design notes:

- The allowed transitions of R4 section 4.1 live in one place (`BookingTransitioner`); an illegal
  transition throws `InvalidBookingStateException`, which the global handler maps to **409**.
- `expiresAt` is `created + paymentWindowMinutes` (default 30). `BookingScheduler` expires unpaid
  bookings and completes confirmed ones whose service end date has passed (FR-23), using an
  injected `Clock` so the behaviour is testable without waiting.
- Optimistic locking (`version`, JPA `@Version`) prevents two concurrent cancellations or a
  cancellation racing the webhook.
- `snapshotDetails` is a JSONB column holding the room or segment details the user saw (AD-06);
  room options are not a separate table (R5 "Not stored").
- Exactly one of `hotelId` / `packageId` is set, matching `itemType`; a flight booking has neither
  and keeps only `externalOfferId` plus the snapshot.
- **[input: Anıl]** payment classes (`PaymentService`, `Payment`, `WebhookEvent`, `IyzicoGateway`),
  refund flow (FR-30, FR-31) and the webhook idempotency key decision left open in R5.

### 3.5 Other modules

| Module | WBS | Owner | Main classes planned | Subsection | Status |
| :-- | :-- | :-- | :-- | :-- | :-- |
| Flights | 2.2–2.4 | Berkay | `FlightProvider` (Duffel / Mock), `FlightService`, `FlightController`, shared offer model | 3.5.1 | **[input: Berkay]** |
| Packages | 4.1–4.2 | Cumali | `Package`, `PackageHotel`, `PackageActivity`, `PackageService`, admin endpoints | 3.5.2 | **[input: Cumali]** |
| Itinerary | 5.1–5.2 | Cumali | `Trip`, `TripDay`, `ItineraryItem`, `ItineraryService` | 3.5.3 | **[input: Cumali]** |
| Administration and statistics | 8.1–8.2 | Deniz | `AdminController`, `StatisticsService` | 3.5.4 | **[input: Deniz]** |
| Recommendation | 9.1 | Deniz | `RecommendationService`, feature vectors, cosine similarity | 3.5.5 | **[input: Deniz]** |
| Email notifications | 11.1 | Deniz | `NotificationService`, templates, `EmailLog` | 3.5.6 | **[input: Deniz]** |
| Reviews and ratings | 12.1–12.2 | Berkay | `Review`, `ReviewService`, average rating projection | 3.5.7 | **[input: Berkay]** |

#### How to fill your subsection

Each module below is already split into the six headings the report needs, so filling one in means
writing text under headings that exist rather than inventing a shape. Sections 3.2 (accounts),
3.3 (hotels) and 3.4 (booking and payment) are worked examples of the same six headings; copy their
level of detail, not their length.

1. **Classes** — a Mermaid `classDiagram` with the entities, the service and the controller, and the
   relations between them. The fields and the methods that matter, not every getter.
2. **Responsibilities** — one line per class saying what it decides. If two classes could own a
   rule, say which one does.
3. **DTOs** — the request and response records with their field types. No entity is ever returned
   directly (section 5.1).
4. **Validation rules** — per field: the rule, and where it is enforced (bean validation, service,
   or database constraint).
5. **Error cases** — the domain exception, the HTTP status it maps to, and the message the user
   sees. Use the statuses in section 5.1; if your module needs one that is not there, say so.
6. **Test cases** — the cases that prove the rules above, named as they will be in the test class.

Two rules keep the merge painless: **edit only your own subsection**, and open the pull request
against the branch `docs/wbs-14.4-software-design`, not against `main`.

The **UI screens** line under each module names the screens in `docs/ui/flow/` that the module has
to serve. If a screen shows a field your design does not produce, that is a gap to raise now rather
than during integration week; `docs/ui/flow/README.md` lists the ones already known.

#### 3.5.1 Flights (WBS-2.2–2.4, Berkay)

UI screens: `03-flight-results.jpeg`, `07-compare-flights.jpeg`.
Related open item: 2, the shared provider interface and the normalized offer model.

**Classes** — *[input: Berkay]*

**Responsibilities** — *[input: Berkay]*

**DTOs** — *[input: Berkay]*

**Validation rules** — *[input: Berkay]*

**Error cases** — *[input: Berkay]*

**Test cases** — *[input: Berkay]*

> From the hotels module: `HotelProvider` / `LiteApiHotelProvider` / `MockHotelProvider` and
> `ProviderUnavailableException` (section 3.3) already have the shape open item 2 asks for. If the
> flights module takes the same shape, the two can be lifted into one shared interface later without
> either service changing.

#### 3.5.2 Packages (WBS-4.1–4.2, Cumali)

UI screens: `05-packages-list.jpeg`, `10-package-detail.jpeg`, `22-packages.jpeg`,
`25-package-edit.jpeg`.
Known integration risk: the packages migration references an `activities` table that no migration
creates (section 4.2).

**Classes** — *[input: Cumali]*

**Responsibilities** — *[input: Cumali]*

**DTOs** — *[input: Cumali]*

**Validation rules** — *[input: Cumali]*

**Error cases** — *[input: Cumali]*

**Test cases** — *[input: Cumali]*

#### 3.5.3 Itinerary (WBS-5.1–5.2, Cumali)

UI screen: `06-itinerary-planner.jpeg`. The screen puts a status on every item (confirmed, planned,
pending payment) and a trip cost on the day strip, so both have to come from somewhere.

**Classes** — *[input: Cumali]*

**Responsibilities** — *[input: Cumali]*

**DTOs** — *[input: Cumali]*

**Validation rules** — *[input: Cumali]*

**Error cases** — *[input: Cumali]*

**Test cases** — *[input: Cumali]*

#### 3.5.4 Administration and statistics (WBS-8.1–8.2, Deniz)

UI screens: `18-admin-overview.jpeg`, `19-bookings.jpeg`, `20-users.jpeg`, `21-offerings.jpeg`,
`24-booking-detail.jpeg`. The overview shows five figures and a fourteen-day bar chart, so the
statistics endpoint has to return the totals and the daily series.

**Classes** — *[input: Deniz]*

**Responsibilities** — *[input: Deniz]*

**DTOs** — *[input: Deniz]*

**Validation rules** — *[input: Deniz]*

**Error cases** — *[input: Deniz]*

**Test cases** — *[input: Deniz]*

#### 3.5.5 Recommendation (WBS-9.1, Deniz)

UI screens: the "Picked for you" rail of `02-home-and-search.jpeg`, and the recommendation slot on
hotel and package detail. The flow says that until a traveller has booked anything the rail shows
the most popular stays instead, so the design needs that fallback.

**Classes** — *[input: Deniz]*

**Responsibilities** — *[input: Deniz]*

**DTOs** — *[input: Deniz]*

**Validation rules** — *[input: Deniz]*

**Error cases** — *[input: Deniz]*

**Test cases** — *[input: Deniz]*

#### 3.5.6 Email notifications (WBS-11.1, Deniz)

UI screen: `14-confirmation-email.jpeg`. Sequence diagrams 6.4 and 6.5 already show when the
confirmation and the refund emails are sent; this subsection says what the classes are.

**Classes** — *[input: Deniz]*

**Responsibilities** — *[input: Deniz]*

**DTOs** — *[input: Deniz]*

**Validation rules** — *[input: Deniz]*

**Error cases** — *[input: Deniz]*

**Test cases** — *[input: Deniz]*

#### 3.5.7 Reviews and ratings (WBS-12.1–12.2, Berkay)

UI screens: `17-write-a-review.jpeg`, `23-reviews.jpeg`, and the review block of
`08-hotel-detail.jpeg`. Sequence diagram 6.6 shows the rule that a review needs a completed booking.

**Classes** — *[input: Berkay]*

**Responsibilities** — *[input: Berkay]*

**DTOs** — *[input: Berkay]*

**Validation rules** — *[input: Berkay]*

**Error cases** — *[input: Berkay]*

**Test cases** — *[input: Berkay]*

> From the hotels module: a hotel carries **two** ratings that must stay separate, our own average
> from these reviews and the provider rating (section 3.3). Whatever shape the average rating
> projection takes, the API has to keep them in two fields.

### 3.6 Frontend component design

| Group | Components | Design rule |
| :-- | :-- | :-- |
| Layout | `AppLayout`, `AdminLayout`, `AuthShell`, `SearchLayout`, `Container`, `Navbar`, `Footer`, `PageHeader`, `SkipLink`, `ModulePlaceholder`, `Grid` | Pages never set page-level margins themselves |
| Form | `Button`, `FormField`, `Input`, `Textarea`, `Select`, `DateInput`, `CheckboxGroup`, `RadioGroup`, `NumberStepper`, `RatingInput`, `SearchBar` | Every input is wrapped in `FormField`, so a label and an error slot always exist |
| Data | `Card`, `ResultList`, `FilterPanel`, `SortSelect`, `CompareTable`, `Table`, `Pagination`, `Tabs`, `SegmentedTabs`, `Steps`, `StatCard`, `SummaryRail`, `Modal`, `ConfirmDialog`, `Toast`, `Spinner`, `Skeleton`, `EmptyState`, `ErrorMessage`, `PriceTag`, `Stars`, `RatingSummary`, `StatusBadge`, `Badge` | Cross-module decisions are owned by one component each (section 2.4) |
| Auth | `AuthProvider`, `useAuth`, `ProtectedRoute`, `RoleRoute` | Authorization is also enforced server-side; the guards only improve the user experience |

Four of these exist because the design flow asks for the same thing on several screens, and a
shared component is how five people avoid building five versions of it:

| Component | The screens it serves | What it decides |
| :-- | :-- | :-- |
| `AuthShell` | 01 | one title over two cards; only the card for the current route carries a form, so a browser never sees two password fields on one screen |
| `SegmentedTabs` | 15, 23 | the chip row with counts; buttons with `aria-pressed`, not a tab list, because it filters a list already on the page |
| `StatCard` | 18 | one figure with its label and comparison; the trend is text, never a colour alone |
| `SummaryRail` | 08, 10, 11 | what is being booked, the price lines, the total, the note and the single action |

The navigation itself is a design decision and is fixed in R7 section 4.2: four items, with flights
and hotels deliberately not among them because the flow makes them tabs inside the search.

### 3.7 Shared provider abstraction (open item 2)

Two modules buy from an outside travel API: flights from Duffel (WBS-2.2) and hotels from LiteAPI
(WBS-3.1). Open item 2 asks for one shape for both. The hotels module already runs on that shape,
so this section writes it down as a proposal rather than leaving two people to design it together:
the flights module adopts it, or says which part does not fit.

#### What the shape is

```mermaid
classDiagram
    class XProvider {
        <<interface>>
        +source() String
        +search(XSearchQuery) List~XOffer~
        +detail(externalId, XSearchQuery) List~XOffer~
    }
    class LiveXProvider {
        -RestClient restClient
        -retry and timeout
    }
    class MockXProvider {
        -seeded JSON resource
    }
    class ProviderUnavailableException
    XProvider <|.. LiveXProvider
    XProvider <|.. MockXProvider
    LiveXProvider ..> ProviderUnavailableException : throws
    XService --> XProvider : chosen by app.x.provider
```

Five rules make it an abstraction rather than two similar classes:

1. **The service never knows which provider it has.** One configuration property
   (`app.hotels.provider`, `app.flights.provider`) picks the bean. No `if liteapi` anywhere above
   the gateway package.
2. **Every provider has a mock twin backed by a seeded JSON resource.** Tests and CI always run on
   the mock, so the pipeline never depends on a sandbox key or on the sandbox being up. This is
   what lets the hotels module have 67 tests that run offline.
3. **One failure type crosses the boundary.** `ProviderUnavailableException` covers unreachable,
   rate limited and provider error alike. The service decides what a failure means for the user;
   the provider does not. In hotels that decision is the FR-13 fallback: serve the last stored
   data and mark the response `fallbackData: true`.
4. **The provider returns a normalized model, never the provider's own JSON.** `HotelOffer` and
   `RoomOffer` are ours; the provider's field names stop at the gateway. Mapping provider
   vocabulary onto ours also stops there — the 118 LiteAPI facility ids map onto our ten amenity
   codes inside `LiteApiHotelProvider`, not in the service.
5. **Optional capability is a default method, not a second interface.** `amenityCodesFor` returns
   an empty map by default, so a provider that cannot supply amenities is still a valid provider
   and nothing above has to check.

#### What is generic and what is not

| Generic across both modules | Stays per module |
| :-- | :-- |
| `source()`, the configuration switch, the mock twin | the search query record (city and stay vs. route and date) |
| `ProviderUnavailableException` and the retry and timeout policy | the offer record (`HotelOffer` vs. a flight offer) |
| the rule that the gateway returns our model | provider vocabulary mapping (facilities vs. fare brands) |
| the rule that only the service interprets a failure | what a failure means (hotels fall back; a flight offer that expired cannot be served stale) |

That last row is why this is **one shape, not one interface**. A generic
`Provider<Q, O>` would force both modules through the same query and offer types, and the two
differ in every field. The value is in the five rules, which a reviewer can check on either module
in a minute.

#### Where it already exists

`HotelProvider`, `LiteApiHotelProvider`, `MockHotelProvider`, `ProviderUnavailableException` and
`HotelProviderConfig` (section 3.3) implement all five rules today, with the mock seeded from
`resources/mock/mock-hotels.json`. The flights module can copy the package layout name for name.

**[input: Berkay — adopt this shape for `FlightProvider`, or name the rule that does not fit]**

---

## 4. Data design

### 4.1 Schema

The frozen ER diagram in R5 is the data contract: 20 tables covering accounts, catalogue
(hotels, amenities, activities, packages), itinerary, booking, payment, reviews and preferences.
It is not repeated here; this section records only the design rules and the additions that follow
from this report.

| Rule | Detail |
| :-- | :-- |
| Keys | `bigint generated always as identity` surrogate keys |
| Timestamps | `created_at`, `updated_at` on every table through `BaseEntity` and JPA auditing |
| Enumerations | Stored as `varchar` with a `CHECK` constraint, values exactly as in R4 section 4 |
| Money | `numeric(12,2)` plus a `char(3)` currency column; never a floating-point type |
| External identity | `(source, external_id)` unique per hotel (AD-10) |
| Soft delete | Only where the requirement asks for it: `activities.active`, `reviews.status = DELETED` |
| Migrations | `V<n>__<snake_case>.sql`, one logical change per file, reviewed by the Data/Database Lead (WBS-13.3); Hibernate runs with `ddl-auto: validate` |

### 4.2 Migration sequence

| Version | Content | Status |
| :-- | :-- | :-- |
| `V1__init_auth_schema.sql` | `roles`, `users`, `user_roles`, seeded role rows | merged |
| `V2__create_bookings.sql` | `bookings` with status check, exclusive arc and indexes | on branch `feat/backend/d-06-booking-api` (Anıl, PR not opened yet); still on the old numeric name |
| `V202611201003__email_create_email_notifications.sql` | email notifications | open PR #25 (Deniz, merge conflict needs to be resolved) |
| `V202611290030__hotels_create_hotels.sql` | `hotels`, `amenities`, `hotel_amenities`, seeded amenity codes | merged to `main` (PR #35, WBS-3.1) |
| `V202611301449__package_create_schema.sql` | `packages`, `package_hotels`, `package_activities` | branch only (Cumali); PR #26 was closed by its author on 2026-11-30 until the gaps are filled. Needs `hotels` and `activities` to exist first |
| later | itinerary, payments, reviews, preferences, activities | per module |

Names follow the team rule `V<yyyyMMddHHmm>__<module>_<description>.sql` (ER v1.3, glossary v1.2);
only the first auth migration keeps `V1__`. The timestamp removes the need to coordinate numbers
between branches, which is why the hotels migration was renamed from `V3__create_hotels.sql`
before review. A migration may still change while its pull request is open; once merged it is never
edited and a new migration is added instead.

**Merge order is not free.** A sweep of all eighteen branches on 2026-12-01 found the five
migrations above and nothing else, and three facts follow from them:

1. The packages schema has a foreign key to `hotels`, so **the hotels migration (WBS-3.1,
   merged in PR #35) must merge before the packages one**. The timestamps already
   order them that way, so this costs nothing as long as the pull requests merge in that order too.
2. The packages schema also references `activities`, and **no migration on any branch creates that
   table**. The packages branch commit says it uses the existing hotels and activities tables; the
   hotels one exists, the activities one does not. Whoever merges first has to bring it, which
   makes it a decision for the packages and administration owners rather than an oversight to fix
   silently.
3. `V2__create_bookings.sql` sorts **below** every timestamped migration. Flyway applies by version
   and `spring.flyway.out-of-order` is left at its default of `false`, so on a database that has
   already applied a `V2026…` migration a later-arriving `V2` fails validation instead of running.
   A fresh database is fine. So either the bookings migration merges before the timestamped ones,
   or it is renamed to the team rule, which is the cheaper of the two and is already asked for.

### 4.3 Additions this report requests on the ER diagram

| Table | Column | Type | Reason |
| :-- | :-- | :-- | :-- |
| `hotels` | `main_photo_url` | `varchar(500)` null | Provider photo URL for cards and detail pages (R7 section 6) |
| `hotels` | `thumbnail_url` | `varchar(500)` null | List thumbnails |
| `packages` | `cover_image_url` | `varchar(500)` null | Package cards |

`hotels.price_level` stays as designed in R5 and is filled by the hotels module using the rule in
section 3.3. **[input: Deniz — confirm these three columns in ER v1.4]**

---

## 5. API design

### 5.1 Conventions

| Topic | Rule |
| :-- | :-- |
| Base path | `/api/v1`, plural nouns (`/hotels`, `/bookings`), kebab-case multiword segments |
| Envelope | Every response is `ApiResponse<T>`: `success`, `message`, `data`, `timestamp` |
| Errors | Thrown as domain exceptions, mapped centrally: 400 validation or bad request, 401 missing or invalid token, 403 wrong role, 404 not found, 409 illegal state transition, 500 unexpected |
| Validation errors | `success: false`, `message: "Validation failed for one or more fields"`, `data` is a field-to-message map |
| Authentication | `Authorization: Bearer <JWT>`; public endpoints are listed explicitly in `SecurityConfig` |
| Dates | `yyyy-MM-dd` for service dates, ISO-8601 instants for timestamps; flight segment times are local airport times without an offset (R6 section 7) |
| Paging | `page` (0-based in the API), `size`, response carries `content`, `page`, `size`, `totalElements` |
| Documentation | springdoc generates `/v3/api-docs`; the committed `openapi.yaml` is the reviewed contract |

### 5.2 Endpoint inventory

| Method and path | Module | Auth | Status |
| :-- | :-- | :-- | :-- |
| `POST /api/v1/auth/register` | accounts | public | implemented |
| `POST /api/v1/auth/login` | accounts | public | implemented |
| `GET /api/v1/users/{id}` | accounts | token | implemented |
| `GET /api/v1/users` | accounts | token (admin in FR-33) | implemented, authorization to tighten |
| `GET /api/v1/health` | platform | public | implemented |
| `POST /api/v1/bookings` | booking | token | on branch `feat/backend/d-06-booking-api` (PR not opened) |
| `GET /api/v1/bookings` | booking | token | on branch `feat/backend/d-06-booking-api` (PR not opened) |
| `GET /api/v1/bookings/{id}` | booking | token (owner) | on branch `feat/backend/d-06-booking-api` (PR not opened) |
| `POST /api/v1/bookings/{id}/cancel` | booking | token (owner) | on branch `feat/backend/d-06-booking-api` (PR not opened) |
| `GET /api/v1/hotels/search` | hotels | public | designed (section 3.3) |
| `GET /api/v1/hotels/{id}` | hotels | public | designed |
| `GET /api/v1/flights/search`, `GET /api/v1/flights/offers/{id}` | flights | public | **[input: Berkay]** |
| `GET /api/v1/packages`, `GET /api/v1/packages/{id}`, admin CRUD | packages | public / admin | **[input: Cumali]** |
| `GET/POST/PUT/DELETE /api/v1/trips/**` | itinerary | token (owner) | **[input: Cumali]** |
| `POST /api/v1/payments/checkout`, `POST /api/v1/payments/webhook` | payment | token / provider signature | **[input: Anıl]** |
| `GET /api/v1/admin/**` | administration | admin | **[input: Deniz]** |
| `GET /api/v1/recommendations` | recommendation | token | **[input: Deniz]** |
| `POST /api/v1/reviews`, `GET /api/v1/hotels/{id}/reviews`, `DELETE /api/v1/admin/reviews/{id}` | reviews | token / admin | **[input: Berkay]** |

### 5.3 Hotel search contract (hotels module, this report)

```
GET /api/v1/hotels/search
  ?city=Istanbul&countryCode=TR
  &checkIn=2026-12-20&checkOut=2026-12-22
  &adults=2&rooms=1&currency=EUR
  &minPrice=&maxPrice=&minRating=&stars=4,5
  &amenities=WIFI,POOL&boardType=BREAKFAST
  &sort=price_asc&page=0&size=20
```

```json
{
  "success": true,
  "message": "Success",
  "data": {
    "content": [
      {
        "hotelId": null,
        "source": "LITEAPI",
        "externalId": "lp6a87c",
        "name": "Example Hotel",
        "city": "Istanbul",
        "countryCode": "TR",
        "stars": 4,
        "priceLevel": 3,
        "mainPhotoUrl": "https://...",
        "ourRating": { "average": 4.3, "count": 18 },
        "providerRating": 8.6,
        "amenities": ["WIFI", "POOL", "BREAKFAST"],
        "offer": {
          "offerId": "short-lived-token",
          "roomName": "Double Room",
          "boardType": "BREAKFAST",
          "maxOccupancy": 2,
          "nightlyAmount": 128.40,
          "totalAmount": 256.80,
          "currency": "EUR",
          "refundable": true,
          "freeCancellationUntil": "2026-12-18T12:00:00Z"
        }
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 188,
    "fallbackData": false
  },
  "timestamp": "2026-11-29T10:00:00"
}
```

`fallbackData: true` marks a response served from seeded data because the provider was unavailable
(FR-13), so the UI can show the agreed warning. `offerId` is passed back when a booking is created
and is never stored for later reuse.

---

## 6. Behavioural design (sequence diagrams)

### 6.1 Registration and login

```mermaid
sequenceDiagram
    actor U as Guest
    participant SPA as React SPA
    participant AC as AuthController
    participant AS as AuthService
    participant UR as UserRepository
    participant J as JwtUtils

    U->>SPA: fills the register form
    SPA->>AC: POST /auth/register
    AC->>AS: register(request)
    AS->>UR: existsByEmail(email)
    alt email already used
        AS-->>AC: BadRequestException
        AC-->>SPA: 400 ApiResponse(success=false)
        SPA-->>U: field error under the email input
    else new account
        AS->>UR: save(user with BCrypt hash, ROLE_USER)
        AS->>J: generateToken(email, roles)
        AS-->>AC: AuthResponse(token, user)
        AC-->>SPA: 201 ApiResponse(data)
        SPA->>SPA: store token, set auth context
        SPA-->>U: logged in, redirected to the requested page
    end
```

### 6.2 Hotel search with provider, cache and fallback (FR-10, FR-11, FR-13)

```mermaid
sequenceDiagram
    actor U as Traveller
    participant SPA as React SPA
    participant HC as HotelController
    participant HS as HotelService
    participant P as HotelProvider
    participant L as LiteAPI sandbox
    participant RR as ReviewRepository

    U->>SPA: city, dates, guests
    SPA->>HC: GET /hotels/search?...
    HC->>HS: search(request)
    HS->>HS: cache lookup (city + dates + occupancy, 5 min)
    alt cache hit
        HS-->>HC: cached offers
    else cache miss
        HS->>P: searchByCity(query)
        P->>L: POST /hotels/rates
        alt provider answers
            L-->>P: rates for N hotels
            P-->>HS: normalized HotelOffer list
        else 429 or 5xx
            L-->>P: error
            P->>P: backoff, then give up
            P-->>HS: seeded fallback offers (fallbackData)
        end
    end
    HS->>RR: average rating and count for known hotels
    HS->>HS: map amenity codes, apply filters, sort, assign price levels
    HS-->>HC: page of offers
    HC-->>SPA: 200 ApiResponse(data)
    SPA-->>U: result list, our rating and provider rating labelled separately
```

### 6.3 Booking creation (FR-20)

```mermaid
sequenceDiagram
    actor U as Traveller
    participant SPA as React SPA
    participant BC as BookingController
    participant BS as BookingService
    participant NG as BookingNumberGenerator
    participant BR as BookingRepository

    U->>SPA: selects a room option
    SPA->>BC: POST /bookings (itemType, offerId, dates, travellers, snapshot)
    BC->>BS: create(request)
    BS->>BS: validate item fields and dates
    BS->>NG: next()
    BS->>BR: save(status=PENDING_PAYMENT, expiresAt=now+30min, snapshot)
    BR-->>BS: booking
    BS-->>BC: BookingResponse
    BC-->>SPA: 201 ApiResponse(data)
    SPA-->>U: checkout step 1 with the snapshot price
```

### 6.4 Payment and confirmation (FR-26, FR-27)

```mermaid
sequenceDiagram
    actor U as Traveller
    participant SPA as React SPA
    participant PC as PaymentController
    participant PS as PaymentService
    participant GW as iyzico sandbox
    participant BS as BookingService
    participant NS as NotificationService

    SPA->>PC: POST /payments/checkout {bookingId}
    PC->>PS: startCheckout(bookingId)
    PS->>GW: create hosted checkout session
    GW-->>PS: checkout URL
    PS-->>SPA: checkout URL (payment PENDING)
    SPA-->>U: redirect to the gateway
    U->>GW: enters card data on the gateway page
    GW->>PC: POST /payments/webhook (signed)
    PC->>PS: handleWebhook(payload, signature)
    PS->>PS: verify signature, ignore a replay (idempotent)
    alt payment succeeded
        PS->>BS: confirm(bookingId)
        BS->>BS: PENDING_PAYMENT to CONFIRMED
        PS->>NS: booking confirmation email
    else payment failed
        PS->>PS: payment FAILED, booking stays PENDING_PAYMENT
    end
    U->>SPA: returns to /checkout/:bookingId
    SPA->>SPA: polls the booking status until it is final
    SPA-->>U: receipt or retry message
```

### 6.5 Cancellation and refund (FR-25, FR-30)

```mermaid
sequenceDiagram
    actor U as Traveller
    participant SPA as React SPA
    participant BC as BookingController
    participant BS as BookingService
    participant PS as PaymentService
    participant GW as iyzico sandbox
    participant NS as NotificationService

    U->>SPA: Cancel booking, confirms in the dialog
    SPA->>BC: POST /bookings/{id}/cancel
    BC->>BS: cancel(id)
    BS->>BS: check owner and allowed transition
    alt status not cancellable
        BS-->>BC: InvalidBookingStateException
        BC-->>SPA: 409 with the reason
    else cancellable
        BS->>BS: status to CANCELLED, cancelledAt set
        opt booking was paid
            BS->>PS: requestRefund(bookingId)
            PS->>GW: refund request
            PS->>PS: payment REFUND_PENDING
            GW->>PS: refund webhook
            PS->>PS: REFUNDED or REFUND_FAILED
            PS->>NS: refund email
        end
        BC-->>SPA: 200 with the new status
    end
```

### 6.6 Review after a completed booking (FR-51, FR-52)

```mermaid
sequenceDiagram
    participant SCH as BookingScheduler
    participant BS as BookingService
    actor U as Traveller
    participant RC as ReviewController
    participant RS as ReviewService
    participant RR as ReviewRepository

    SCH->>BS: completeFinished() (service end date passed)
    BS->>BS: CONFIRMED to COMPLETED
    U->>RC: POST /reviews {bookingId, rating, comment}
    RC->>RS: create(request)
    RS->>RS: booking belongs to the user and is COMPLETED
    RS->>RR: no earlier review for this user and target, ever
    alt rule violated
        RS-->>RC: BadRequestException
        RC-->>U: 400 with the reason
    else allowed
        RS->>RR: save(status=PUBLISHED)
        RS-->>RC: ReviewResponse
        RC-->>U: 201, hotel average rating recalculated
    end
```

### 6.7 Scheduled state transitions (FR-23)

```mermaid
sequenceDiagram
    participant SCH as BookingScheduler
    participant BS as BookingService
    participant BR as BookingRepository
    participant NS as NotificationService

    loop every fixed delay
        SCH->>BS: expireOverdue()
        BS->>BR: find PENDING_PAYMENT with expiresAt < now
        BS->>BR: transition each to EXPIRED (optimistic lock)
        SCH->>BS: completeFinished()
        BS->>BR: find CONFIRMED with serviceEndDate < today
        BS->>BR: transition each to COMPLETED
        BS->>NS: notify where the glossary requires it
    end
```

---

## 7. Cross-cutting design

| Concern | Design |
| :-- | :-- |
| Authentication | Stateless JWT (HS256, 24 h). The secret comes from `JWT_SECRET`; no secret is committed |
| Authorization | Public endpoints listed in `SecurityConfig`; everything else needs a token; admin endpoints additionally need `ROLE_ADMIN` (method security). The SPA guards mirror this but never replace it |
| Input validation | Jakarta Bean Validation on request DTOs; business rules in services. The client shows field errors from the returned map |
| Error handling | Services throw domain exceptions; `GlobalExceptionHandler` converts them into the envelope. No stack trace or SQL text ever reaches a client |
| Logging and audit | `LoggingAspect` logs service entry, exit and duration; `created_at` / `updated_at` give row-level audit. No password, token or card data is logged |
| Transactions | `@Transactional` at the service layer; one booking creation is one transaction. `@Version` guards concurrent booking updates |
| External calls | Timeouts on every provider call, exponential backoff on 429, mock providers in tests and CI, clear error plus fallback data when a provider fails |
| Caching | Short-lived in-memory cache for identical searches (5 minutes), which also protects the sandbox quotas |
| Time | Service dates as `LocalDate`, timestamps as `Instant` in UTC; flight segment times kept as local airport times with the airport code, because no time-zone source is in scope |
| Currency | Stored and displayed as returned by the provider, never converted (AD-11) |
| Configuration | Twelve-factor style: every value has an environment-variable fallback (`DB_URL`, `JWT_SECRET`, `HOTEL_PROVIDER`, `LITEAPI_KEY`, …); profiles `dev`, `test`, `prod` |
| Accessibility | Keyboard reachable, labelled inputs, visible focus, contrast at least 4.5:1, status never signalled by colour alone (R7 section 1) |

---

## 8. Deployment design

```mermaid
flowchart LR
    dev["Developer"] -->|pull request| gh["GitHub"]
    gh -->|Backend CI: mvn verify| ci1{{green}}
    gh -->|Frontend CI: lint, tsc, vitest, build| ci2{{green}}
    ci1 --> mainbr["main branch"]
    ci2 --> main
    main -->|CD backend| vm["Cloud VM: docker compose<br/>backend + postgres"]
    mainbr -->|CD frontend| host["Static hosting: dist/"]
    vm --> dump[("Scheduled pg_dump<br/>to cloud storage")]
```

| Environment | Database | Mail | Providers | Notes |
| :-- | :-- | :-- | :-- | :-- |
| Local dev | PostgreSQL container | Mailpit | sandbox keys or mock | `docker compose up -d`, then `mvn spring-boot:run` and `npm run dev` |
| CI | H2 (`test` profile) | disabled | mock only | No network calls, so the pipeline is deterministic |
| Cloud (demo) | PostgreSQL container on the VM | SMTP provider | sandbox keys | Public URL needed for the payment webhook (WBS-10.3) |

A release is a merge to `main`: the backend image is rebuilt and restarted on the VM, the frontend
`dist/` is published to static hosting. The database schema is migrated by Flyway at backend
start-up. Backups are a scheduled `pg_dump` with one tested restore (WBS-10.4).

**[input: Murat]** final VM provider, domain names, pipeline secrets and the rollback step.

---

## 9. Traceability

| FR | WBS | Module | Main classes or endpoints | UI screen (R7 section 4 / design flow) |
| :-- | :-- | :-- | :-- | :-- |
| FR-01…FR-06 | 1.1, 1.2 | accounts | `AuthService`, `JwtAuthenticationFilter`, `/auth/**` | flow 01; profile in R7 section 4.1 |
| FR-07…FR-09 | 2.2–2.4 | flights | `FlightProvider`, `FlightService`, `/flights/**` | flow 03 |
| FR-13 | 2.2, 3.1 | shared client | mock providers, `fallbackData` flag | flow 03, 04 |
| FR-10…FR-12 | 3.1, 3.2 | hotels | `HotelProvider`, `HotelService`, `/hotels/**` | flow 04, 08 |
| FR-14…FR-15 | 4.1, 4.2 | packages | `PackageService`, `/packages/**` | flow 05, 10 |
| FR-16…FR-19 | 5.1, 5.2 | itinerary | `ItineraryService`, `/trips/**` | flow 06 |
| FR-20…FR-25 | 6.1, 6.2 | booking | `BookingService`, `BookingTransitioner`, `BookingScheduler` | flow 11, 15 |
| FR-26…FR-31 | 7.1, 7.2 | payment | `PaymentService`, `/payments/**` | flow 11 |
| FR-32…FR-37 | 8.1, 8.2 | administration | `AdminController`, `StatisticsService` | flow 18, 19 |
| FR-38…FR-41 | 9.1 | recommendation | `RecommendationService`, preferences | flow 08, 10; profile in R7 section 4.1 |
| FR-42…FR-46 | 10.1–10.4 | platform | OpenAPI docs, docker compose, CI/CD workflows, pg_dump backups | — |
| FR-47…FR-50 | 11.1 | email | `NotificationService`, templates, email notification records | — |
| FR-51…FR-53 | 12.1, 12.2 | reviews | `ReviewService`, `/reviews/**` | flow 08, 10, 23 |
| FR-54 | 13.5, 13.6 | frontend shell | `AppLayout`, `api/client.ts`, `AuthProvider`, the shared component library | every flow screen |
| FR-55 | 13.2, 13.3 | database schema | Flyway migrations with `ddl-auto: validate` | — |
| FR-56 | 13.4 | API conventions | `ApiResponse` envelope, `GlobalExceptionHandler`, `openapi.yaml` | — |
| FR-57 | 14.1–14.4 | documentation | this report, glossary, ER diagram, UI design, decision log | — |
| FR-58 | 15.1, 15.2 | end to end | every module on the cloud deployment, integration tests | — |

> **Numbering note.** The ids are those of the **Requirements Analysis Report**, which the team chose
> as the single list: the specification was shortened into it because of the word limit, so the
> analysis report carries the current numbering. Two pairs were merged there — flight comparison with
> flight detail, and hotel comparison with hotel detail — which is why this table has 58 requirements
> where the older specification had 62.

Non-functional requirements of R3 section 2.2 are addressed in sections 7 (security, validation,
logging, time and currency), 8 (deployment, backups) and 2.6 (architectural decisions).

---

## 10. Design verification

| Check | How it is verified |
| :-- | :-- |
| Layer rules | Pull-request review against R8; controllers contain no business logic or queries |
| Schema matches the frozen ER | Flyway builds the schema, Hibernate runs with `ddl-auto: validate`, so a mismatch fails the build |
| Glossary values are the only vocabulary | Enumerations in the backend, `api/types.ts` in the frontend, `CHECK` constraints in the database |
| Status transitions | Unit tests per transition in `BookingTransitionerTest` and `BookingServiceTest` |
| Provider failures | Mock providers plus tests for 429 and 5xx paths |
| API contract | springdoc output compared with the committed `openapi.yaml` |
| UI consistency | Shared component library; a new colour or spacing value is a review finding |

## 11. Open items

| # | Item | Owner | Needed by |
| :-- | :-- | :-- | :-- |
| 1 | `openapi.yaml` (WBS-13.4) is not in the repository | Murat | 2026-12-02 |
| 2 | Shared provider interface and normalized offer model (WBS-2.2). **Proposal written in section 3.7 on 2026-12-01**, from the shape the hotels module already runs on; what is left is for the flights module to adopt it or name the rule that does not fit | Berkay | 2026-12-02 |
| 3 | Webhook idempotency key (R5 open item) | Anıl | 2026-12-02 |
| 4 | ER v1.4 with the three image URL columns (section 4.3) | Deniz | 2026-12-02 |
| 5 | `GET /auth/me` and the password reset classes | Murat | 2026-12-05 |
| 6 | Tightening `GET /api/v1/users` to admin only (FR-33) | Murat | before integration |
| 7 | Currency display rule when flights are EUR and hotels another currency | team decision | 2026-12-02 |
| 8 | ~~Requirement numbers differ between the two requirement documents~~ **Decided on 2026-11-30**, and the Requirements Analysis Report **merged to `main` on 2026-12-01**. That makes the remaining housekeeping urgent rather than tidy: `main` now carries **three** requirement documents side by side — `RequirementsAnalysis.md` (the single list), `requirements-spec-v1.1.md` and `RequirementsSpec.md` (the oldest copy). Two of them should be deleted or marked superseded in their own changelog, because anyone opening the repository today can pick up the wrong list | Cumali | 2026-12-02 |

## 12. Inputs needed per member

Each owner fills **their own subsection of 3.5** — the six headings are already there — and adds one
row per endpoint to section 5.2, as a pull request against the branch
`docs/wbs-14.4-software-design` by **2026-12-02**. Because each person edits only their own
subsection, seven people can work on this file without a single conflict.

| Member | Sections to fill |
| :-- | :-- |
| Murat Toprak | 3.2 (password reset, `/auth/me`), 5.2 (auth and admin authorization), 8 (deployment details), open items 1, 5, 6 |
| Mehmet Berkay Balcı | 3.5 flights and reviews, 5.2 flight and review endpoints, open item 2 |
| İnci Ganbarlı | 2.4, 3.3, 3.6, 4.3, 5.3, 6.2 (done in this draft), compilation of v1.0 |
| Cumali Sarı | 3.5 packages and itinerary, 5.2 package and trip endpoints |
| Anıl Tevek | 3.4 payment classes, 5.2 payment endpoints, 6.4 and 6.5 confirmation, open item 3 |
| Deniz Sipahi | 3.5 administration, recommendation and email, 5.2 admin endpoints, open item 4 |
