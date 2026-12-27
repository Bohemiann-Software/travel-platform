# Software Engineering — Test Specification

## Cover Page

| Field | Details |
|---|---|
| **Course** | BLG 411E Software Engineering |
| **Report name** | Test Specification |
| **Project title** | Shahrud |
| **Group name / number** | Bohemian Software |
| **Group members** | Murat Toprak — 150230010, Mehmet Berkay Balcı — 150230090, İnci Ganbarlı — 912600268, Cumali Sarı — 150230038, Anıl Tevek — 110190202, Deniz Sipahi — 150230006 |
| **Instructor** | Tolga Ovatman |
| **Submission date** | 2026-12-27 |
| **Document version** | 1.0 |

---

## Change Log

Table 0.1 tracks revisions of this Test Specification against frozen baseline `b97b831` and earlier project documents.

| Version | Date | Author(s) | Section(s) affected | Change type | Description of change |
|---|---|---|---|---|---|
| 1.0 | 2026-12-27 | Group Bohemian Software | Sections 1–4 | Added | Complete Test Specification covering plan, equivalence partitions, white-box/black-box suites, security/performance/load benchmarks, coverage, and live results on frozen build `b97b831`. |

---

## 1. Introduction

This document defines the test plan, verification techniques, and observed results for **Shahrud**, a cloud-hosted travel planning and booking platform (BLG 411E, Deliverable `D-15`). It verifies functional requirements (`FR-01`–`FR-62`), non-functional requirements (`NFR-01`–`NFR-14`), use cases (`UC-01`–`UC-23`), and design components (`CMP-01`–`CMP-12`) from *Requirements Specification v1.2* and *Design Specification v1.0*.

**System under test.** Shahrud comprises two independently deployed services backed by managed PostgreSQL:

- **Backend API (`CMP-01`–`CMP-11`):** Java 17 / Spring Boot 3.3.4 modular monolith on Render Free tier (`https://api.bohemian-software.online`, 512 MB RAM, SerialGC, 40 Tomcat threads, HikariCP max 5 connections) with Neon PostgreSQL (`eu-central-1`, 36 Flyway migrations, 27 tables).
- **Web Frontend (`CMP-12`):** React 19 / TypeScript / Vite 8 SPA (`https://bohemian-software.online`).
- **External integrations:** Duffel (flights), LiteAPI (hotels, `mock` active on live), iyzico (sandbox checkout/V3 HMAC webhooks), and Resend/SMTP (emails).

**Code-freeze execution.** All runs in Section 4 targeted frozen commit `b97b831` (2026-12-24) with zero edits to tracked repository files (`git diff` empty). White-box coverage, mutation, and static audits ran in an isolated out-of-tree copy; live black-box, Playwright E2E, accessibility, security, and load/stress suites targeted the deployed cloud URLs using one reusable traveler account (`test@testing.com`) to avoid exhausting external email or travel API quotas.

---

## 2. Test Plan

### 2.1 Testing Strategy

**Selected strategy:** Hybrid **Bottom-Up + Risk-Based Incremental Verification** structured along a five-stage pipeline. Unit tests verify domain invariants, state machines, mappers, and React components first; slice and Spring integration tests validate HTTP controllers, JWT filters, and Flyway SQL constraints; live black-box, real-browser E2E, WCAG accessibility, OWASP API security, and load/stress benchmarks verify cloud behavior against `FR-62` and `NFR-01`–`NFR-14`.

**Rationale:** Shahrud is a modular monolith (`CMP-01`–`CMP-12`) combining strict stateful rules (booking transitions `FR-26`, idempotent webhooks `FR-32`, RBAC `NFR-02`) with constrained cloud resources (Render 512 MB, HikariCP 5 connections). Isolated unit tests provide rapid deterministic feedback, while live verification surfaces production-only defects (CORS policy, pool starvation, layout shift, OpenAPI drift) that mocked tests cannot detect.

```mermaid
flowchart TB
    U["Stage 1: Unit & White-Box (1,155 tests · JaCoCo · Vitest v8 · PITest)"]
    S["Stage 2: Static, SAST, SCA & Schema (SpotBugs · OSV.dev · npm audit · Flyway)"]
    I["Stage 3: Integration & Live Black-Box (264 IT · 38 live BVA/OpenAPI cases)"]
    E["Stages 4–5: Live E2E & Accessibility (Playwright Desktop/Mobile · axe-core WCAG 2.1 AA)"]
    N["Stages 6–8: Live Security, Perf & Load (OWASP API · TLS/Headers · Lighthouse · 20–60 VU Load)"]
    U --> S --> I --> E --> N
```

*Figure 2.1: Staged verification flow progressing from isolated white-box analysis to live cloud benchmarking.*

Table 2.1 defines the scope, environment, entry conditions, and completion criteria for each testing stage.

| Stage | Components or behaviors under test | Environment and test data | Entry condition | Completion criterion |
|---|---|---|---|---|
| Unit | Entities, services, mappers, pricing, recommender, React pages/hooks/components (`CMP-01`–`CMP-12`) | JUnit 5, Mockito, AssertJ (BE); Vitest 5.1, RTL, jsdom (FE); deterministic fixtures | Clean compile (`mvn test-compile`, `tsc --noEmit`) & `eslint` | 100% unit tests pass; JaCoCo line ≥ 85%, Vitest line ≥ 75%, PITest score recorded |
| Integration | Controllers (`MockMvc`), JWT filter, JPA repositories, Flyway SQL constraints, webhooks (`CMP-01`–`CMP-11`) | Spring `test` profile (H2 PostgreSQL mode) locally; PostgreSQL 16 + Mailpit Testcontainers in CI | Unit stage passing; all 36 Flyway scripts present | All non-Docker ITs pass locally; Docker-only ITs logged as Blocked (run in CI) |
| System | Live API BVA/contract, browser flows (`SC-01`–`SC-12`), WCAG 2.1 AA, OWASP API, Lighthouse, load/stress | Live cloud URLs, Playwright Chromium Desktop (`1440×900`) & Pixel 7 (`390×844`), `test@testing.com` | Frozen build `b97b831` live; `/api/v1/health` returns `200` | All suites executed; temp E2E trip deleted; defects logged with reproducible evidence |

**Execution order, data hygiene, and regression policy.** Stages run sequentially (Unit → Static → Integration/Black-Box → E2E/A11y → Security/Performance/Load). Local Spring tests roll back via `@Transactional` on ephemeral H2. On live, invalid BVA calls fail validation before persistence, E2E deletes its single temporary trip in a `finally` block, and load tests issue strictly read-only/cached requests. Post-freeze fixes require re-running affected suites plus both GitHub Actions pipelines (`backend-ci.yml`, `frontend-ci.yml`).

### 2.2 Test Subjects

Table 2.2 maps every component (`CMP-01`–`CMP-12`) from *Design Specification v1.0* to its deliverables, requirements, use cases, and verification layers.

| Component | Deliverable | Primary Artifacts | Requirements | Use Cases | Test Layers |
|---|---|---|---|---|---|
| `CMP-01` | D-01 Auth | `AuthController`, `UserController`, `AuthService`, `JwtUtils`, `SecurityConfig` | `FR-01`–`06`, `NFR-01`–`02` | `UC-01`–`04` | Unit, IT, Live BB/E2E, Security |
| `CMP-02` | D-02 Flights | `FlightController`, `FlightService`, `DuffelFlightProvider`, `ProviderRateLimiter` | `FR-07`–`11`, `NFR-05`–`06` | `UC-05` | Unit, IT, Live BB/E2E, Cache/Load |
| `CMP-03` | D-03 Hotels | `HotelController`, `HotelService`, `LiteApiHotelProvider`, `LiteApiMapper` | `FR-11`–`15`, `NFR-05`–`06` | `UC-06` | Unit, IT, Live BB/E2E, Cache/Load |
| `CMP-04` | D-04 Packages | `PackageController`, `PackageService`, `PackageCapacityService`, `PackageMapper` | `FR-16`–`18`, `NFR-05` | `UC-07`, `08` | Unit, IT, Live BB/E2E, Load/Stress |
| `CMP-05` | D-05 Itinerary | `TripController`, `TripService`, `Trip`, `TripDay`, `ItineraryItem` | `FR-19`–`23` | `UC-09` | Unit, IT, Live BB/E2E |
| `CMP-06` | D-06 Booking | `BookingController`, `BookingService`, `BookingTransitioner`, `BookingScheduler`, `BookingPriceResolver` | `FR-24`–`29`, `NFR-09` | `UC-10`, `12`, `13`, `20` | Unit, Mutation, IT, Live BB/Load |
| `CMP-07` | D-07 Payment | `PaymentController`, `PaymentService`, `IyzicoPaymentGateway`, `IyzicoSignature` | `FR-30`–`35`, `NFR-03`, `09` | `UC-11`, `13`, `14` | Unit, IT, Webhook Security |
| `CMP-08` | D-08 Admin | `AdminController`, `AdminUploadController`, `LandingSlideController`, `AdminService`, `UploadService` | `FR-35`–`41`, `NFR-02` | `UC-08`, `14`–`16` | Unit, Mutation, IT, Live RBAC/Upload |
| `CMP-09` | D-09 Recommend | `RecommendationController`, `UserPreferenceController`, `Recommender` | `FR-42`–`45` | `UC-17` | Unit, Mutation, IT, Live BB |
| `CMP-10` | D-10 Email | `ResendEmailService`, `SmtpEmailService`, `EmailTemplates`, `EmailNotificationRepository` | `FR-51`–`54` | `UC-19` | Unit, Testcontainers IT (CI) |
| `CMP-11` | D-11 Reviews | `ReviewController`, `ReviewService`, `ReviewRepository` | `FR-40`, `FR-55`–`57` | `UC-16`, `18` | Unit, IT, Live BB |
| `CMP-12` | D-12 Frontend | `router.tsx`, `AuthProvider`, `ProtectedRoute`, `RoleRoute`, `AppLayout`, `pages/*`, `api/*` | `FR-58`, `62`, `NFR-07`, `13` | `UC-22`, `23` | Vitest, Playwright, axe-core, Lighthouse |

### 2.3 Black Box Testing

#### 2.3.1 Equivalence Partitioning

Inputs across all public and authenticated API surfaces are divided into non-overlapping valid and invalid equivalence classes with explicit boundary values based on *Requirements Specification v1.2*, Jakarta Bean Validation, and PostgreSQL `CHECK` constraints (Table 2.3). Separate invalid classes isolate distinct failure modes (missing parameter vs. format error vs. business-rule violation).

| Input Domain (Req) | Valid Class | Invalid Classes (Distinct Rules) | Boundary Values |
|---|---|---|---|
| Credentials (`FR-01`, `02`) | `VC-1`: Valid email + password ≥ 8 chars + non-blank names | `IC-1a`: Bad email (`400`); `IC-1b`: Short pw / blank names (`400`); `IC-1c`: Wrong pw (`401`); `IC-1d`: Malformed JSON (`400`) | Password len `3` vs `8`; empty `""` |
| Auth header (`FR-06`, `NFR-02`) | `VC-2`: Valid signed HS256 Bearer JWT with required role | `IC-2a`: Missing header (`401`); `IC-2b`: Malformed/tampered/`alg:none` JWT (`401`); `IC-2c`: `ROLE_USER` on admin route (`403`) | `ROLE_USER` vs `ROLE_ADMIN` |
| Flight search (`FR-07`, `NFR-14`) | `VC-3`: Valid IATA codes + future ISO date + `adults ≥ 1` | `IC-3a`: Missing required params (`400`); `IC-3b`: Past departure date (`400`) | `2020-01-01` vs `2027-06-15` |
| Hotel search (`FR-12`, `NFR-14`) | `VC-4`: Non-blank city + `checkIn < checkOut` + `adults ≥ 1` | `IC-4a`: Missing required params (`400`); `IC-4b`: `checkOut < checkIn` (`400`) | `checkOut = checkIn - 5d` vs `+3d` |
| Resource ID (`FR-17`, `28`, `60`) | `VC-5`: Existing positive integer (`id = 4`) | `IC-5a`: Nonexistent positive ID (`999999999` → `404`); `IC-5b`: Non-numeric string (`"not-a-number"` → `400`) | `4`, `999999999`, `"not-a-number"` |
| Trip input (`FR-19`, `NFR-14`) | `VC-6`: Non-blank title/dest + `startDate ≤ endDate` | `IC-6a`: Blank title (`400`); `IC-6b`: `endDate < startDate` (`400`) | Empty `""`; `endDate < startDate` |
| Booking input (`FR-24`) | `VC-7`: `itemType ∈ {FLIGHT, HOTEL, PACKAGE}`, `travelerCount ≥ 1` | `IC-7a`: `travelerCount = 0` (`400`); `IC-7b`: Unknown enum `"CRUISE"` (`400`) | `travelerCount = 0` vs `1` |
| Review input (`FR-55`, `56`) | `VC-8`: `rating ∈ [1, 5]` + caller owns `COMPLETED` booking | `IC-8a`: `rating = 0` (`400`); `IC-8b`: `rating = 6` (`400`); `IC-8c`: Rating `5` without completed booking (`400`/`403`/`404`) | `0`, `1`, `5`, `6` |
| Upload file (`FR-18`, `CMP-08`) | `VC-9`: Valid JPEG/PNG/WebP/GIF magic bytes, ≤ 8 MB | `IC-9a`: Non-image bytes named `.jpg` (`400`); `IC-9b`: Empty or > 8 MB (`400`) | 12-byte text as `disguised.jpg` |

#### 2.3.2 Black Box Test Cases

Table 2.4 links every planned live contract (`CT-01`–`02`), API BVA (`BB-01`–`35`), and browser E2E (`E2E-01`–`05`) case to its use case and equivalence class. Invalid cases vary one input while holding all others valid.

| Test ID | Use Case | Req(s) | Class(es) | Action / Representative Input | Expected Result |
|---|---|---|---|---|---|
| `CT-01`–`02` | `UC-21` | `FR-46`, `61` | Spec & parity | Fetch live `/v3/api-docs`; diff operations & server URL vs `openapi.yaml` | `200 OK`; 0 missing/stale ops; prod server URL matches |
| `BB-01` | `UC-21` | `FR-46`, `60` | Liveness | `GET /api/v1/health` | `200 OK`, `ApiResponse` envelope (`success: true`) |
| `BB-02`–`06` | `UC-01`, `02` | `FR-01`, `02`, `60` | `VC-1`, `IC-1a`–`d` | Login valid / wrong pw / bad email / bad JSON; register invalid payload | `200`+JWT, `401`, `400`, `400`, `400` (0 emails/users created) |
| `BB-07`–`08` | `UC-04` | `FR-05`, `06` | `IC-2a`, `VC-2` | `GET /api/v1/auth/me` without JWT / with valid JWT | `401` / `200` matching `test@testing.com` |
| `BB-09`–`13` | `UC-07`, `22` | `FR-16`, `17`, `58`, `60`, `NFR-14` | `VC-5`, `IC-5a`–`b` | `GET /landing/slides`, `/packages`, `/packages/4`, `/packages/999999999`, `/packages/not-a-number` | `200` (`EUR` only), `200`, `404`, `400` |
| `BB-14`–`17` | `UC-05` | `FR-07`, `11`, `NFR-14` | `VC-3`, `IC-3a`–`b` | `/flights/airports?query=IST`; `/flights/search` empty, `2020-01-01`, valid `IST→LHR` `2027-06-15` | `200`, `400`, `400`, `200` |
| `BB-18`–`20` | `UC-06` | `FR-12`, `11`, `NFR-14` | `VC-4`, `IC-4a`–`b` | `/hotels/search` empty, `checkOut < checkIn`, valid `Istanbul` `2027-06-15..18` | `400`, `400`, `200` |
| `BB-21`–`23` | `UC-09` | `FR-19`, `NFR-14` | `VC-6`, `IC-6a`–`b` | `GET /trips`; `POST /trips` with `endDate < startDate` and blank title | `200`, `400`, `400` |
| `BB-24`–`27` | `UC-10`, `12` | `FR-24`, `28`, `60` | `VC-7`, `IC-7a`–`b`, `5a` | `GET /bookings`; `POST /bookings` `travelerCount=0`, `itemType=CRUISE`; `GET /bookings/999999999` | `200`, `400`, `400`, `404` |
| `BB-28`–`31` | `UC-18` | `FR-55`, `57` | `VC-8`, `IC-8a`–`c` | `GET /reviews?packageId=4`; `POST /reviews` `rating=0`, `rating=6`, unbooked `rating=5` | `200`, `400`, `400`, `400`/`403`/`404` |
| `BB-32`, `32b`, `33` | `UC-17` | `FR-42`–`44` | Valid auth | `GET /recommendations/packages`, `/recommendations/hotels`, `/users/me/preferences` | `200 OK` with ranked/fallback items |
| `BB-34`–`35` | `UC-21`, `22` | `FR-60`, `NFR-14` | Format & errors | Verify ISO-8601 UTC timestamps; `GET /api/v1/nonexistent-endpoint-check` | All ISO-8601 UTC; `404` (not `500`) |
| `E2E-01`–`05` | `UC-02`, `04`–`07`, `09`, `12`, `15`, `22`–`23` | `FR-02`–`23`, `28`, `36`, `58`, `62`, `NFR-07` | Live browser Desktop & Mobile | Playwright Chromium (`1440×900` & Pixel 7): landing/mobile menu (`01`), packages (`02`), cached flights/hotels (`03`), auth/profile/bookings/`/admin` block (`04`), trip CRUD & navbar-free print view (`05`, desktop) | All flows render; 0 console/5xx/overflow errors; temp trip deleted |

### 2.4 White Box Testing

#### 2.4.1 Source Code Structure

Build `b97b831` comprises **265 compiled Java classes** in `backend/src/main/java/com/travelplatform` (18 packages; 5,227 lines; 2,598 branches) and **181 TypeScript/TSX modules** in `frontend/src` (22 directories; 4,899 lines; 5,967 branches). Table 2.5 links packages to design components and identifies high-complexity verification targets.

| Package / Module | Component | Core Classes / Files | Critical Branch / Path Logic |
|---|---|---|---|
| `config`, `controller.Auth/User`, `service.Auth/User` | `CMP-01` | `SecurityConfig`, `JwtUtils`, `AuthService`, `UserService` | JWT parsing, bcrypt hashing, deactivated-user block, RBAC filter chain |
| `service.Flight*`, `service.gateway.Duffel*` | `CMP-02` | `FlightService`, `DuffelFlightProvider`, `ProviderRateLimiter` | Filtering/sorting, 5-min cache, 429 rate-limit backoff, fallback |
| `service.Hotel*`, `service.gateway.LiteApi*` | `CMP-03` | `HotelService` (cc=153), `LiteApiMapper` (cc=119), `LiteApiHotelProvider` | Room/amenity mapping, date checks, fallback, hotel persistence |
| `service.Package*`, `mapper.Package*` | `CMP-04` | `PackageService` (cc=196), `PackageCapacityService`, `PackageMapper` | Departure capacity math, discounts, starting-country filter, active gating |
| `service.TripService`, `entity.Trip*` | `CMP-05` | `TripService` (cc=102), `Trip`, `TripDay`, `ItineraryItem` | Owner-only access, day generation, item ordering, booking drafts |
| `service.Booking*`, `service.pricing.*` | `CMP-06` | `BookingService`, `BookingTransitioner`, `BookingScheduler`, `BookingPriceResolver` | State transitions (`FR-26`), cancel race safety, expiry scheduler, snapshots |
| `service.Payment*`, `service.gateway.Iyzico*` | `CMP-07` | `PaymentService` (cc=92), `IyzicoSignature`, `IyzicoPaymentGateway` | Hosted checkout, V3 HMAC verification, webhook replay (`FR-32`), refunds |
| `service.Admin*`, `UploadService`, `LandingSlideService` | `CMP-08` | `AdminService`, `UploadService`, `LandingSlideService`, `AdminController` | User deletion safeguards (`FR-37`), magic-byte upload check, revenue stats |
| `service.recommendation.*` | `CMP-09` | `Recommender` (cc=79), `RecommendationService`, `UserPreferenceService` | Cosine similarity vector scoring (`FR-43`), cold-start fallback (`FR-44`) |
| `service.email.*`, `EmailNotification*` | `CMP-10` | `ResendEmailService`, `SmtpEmailService`, `EmailTemplates` | Synchronous send, `SENT`/`FAILED` audit logging, non-fatal isolation |
| `service.ReviewService`, `ReviewController` | `CMP-11` | `ReviewService`, `ReviewRepository` | `COMPLETED` booking check (`FR-55`), one-per-target rule (`FR-56`), averages |
| `frontend/src/{api,auth,components,pages/*}` | `CMP-12` | `router.tsx`, `AuthProvider`, `ProtectedRoute`, `RoleRoute`, module pages | Route guards, API error mapping, responsive shell & keyboard a11y |

#### 2.4.2 Unit Tests and Required Mocks

The codebase contains **141 unit/slice suites** (70 backend JUnit 5 suites = **699 tests**; 71 frontend Vitest suites = **456 tests**; total **1,155 unit tests**) plus **36 integration suites** (31 local Spring/H2 suites = **236 tests**; 5 Docker Testcontainers suites = **28 tests**; total **264 integration tests**). Table 2.6 maps all test suites to exercised artifacts and explains mocking choices.

| Test IDs | Comp. | Automated Test Suites (Count) | Source Artifacts | Mock / Isolation Strategy |
|---|---|---|---|---|
| `UNIT-01`–`08`, `IT-01`–`03` | `CMP-01` | `AuthServiceTest`, `UserControllerTest`, `EmailAddressTest`, `JwtSecurityIntegrationTest`, `PasswordResetIntegrationTest`, `PasswordResetSchemaTest`* (4U + 3IT) | `AuthService`, `UserController`, `JwtUtils`, `SecurityConfig` | Mockito replaces repositories/encoder/email in unit tests to isolate JWT & auth logic; MockMvc + H2 test full filter chain. |
| `UNIT-09`–`16` | `CMP-02` | `FlightControllerTest`, `FlightServiceTest`, `AirportCatalogTest`, `DuffelFlightProviderTest`, `DuffelOfferMapperTest`, `FlightSearchCriteriaTest`, `MockFlightProviderTest`, `ProviderRateLimiterTest` (8U) | `FlightService`, `DuffelFlightProvider`, `ProviderRateLimiter` | Stubbed HTTP client & fixed `Clock` deterministically test caching, 429 rate limiting, and fallback without Duffel quota. |
| `UNIT-17`–`22`, `IT-04` | `CMP-03` | `HotelControllerTest`, `HotelServiceTest`, `HotelRepositoryTest`, `LiteApiHotelProviderTest`, `MockHotelProviderTest`, `HotelModuleIntegrationTest` (6U + 1IT) | `HotelService`, `LiteApiHotelProvider`, `HotelRepository` | Classpath JSON fixtures (`liteapi_*.json`) and mocked HTTP isolate LiteAPI mapping and fallback. |
| `UNIT-23`–`30`, `IT-05`–`09` | `CMP-04` | `PackageControllerTest`, `PackageServiceTest`, `TravelPackageDiscountTest`, `PackageMapper*Test` (3), `PackageCapacityIntegrationTest`, `*MigrationTest` (8U + 5IT) | `PackageService`, `PackageMapper`, `PackageCapacityService` | Mocked repositories isolate capacity/discount math; raw Flyway SQL tests on H2 verify DB constraints. |
| `UNIT-31`–`32`, `IT-10` | `CMP-05` | `TripServiceTest`, `TripControllerIntegrationTest` (2U + 1IT) | `TripService`, `TripController` | Mocked `CurrentUserProvider`/repos test owner isolation; Spring IT verifies trip/day/item persistence. |
| `UNIT-33`–`46`, `IT-11`–`15` | `CMP-06` | `Booking*Test` (14U incl. `BookingTransitionerTest`, `BookingSchedulerTest`, `BookingPriceResolverTest`, `BookingStatusTest`) + 5 IT (`BookingApi*`, `BookingCancelRaceTest`, `BookingTransitionerDbTest`, `BookingMigrationTest`, `BookingRepositoryTest`) | `BookingService`, `BookingTransitioner`, `BookingScheduler`, `BookingPriceResolver` | Fixed `Clock` isolates expiry/completion (`FR-27`). `BookingTransitionerTest` and `BookingStatusTest` need **no mocks** (pure domain logic). |
| `UNIT-47`–`55`, `IT-16`–`21` | `CMP-07` | `Payment*Test`, `Iyzico*Test`, `MockPaymentGatewayTest`, `SingleCheckoutGatewayTest` (9U) + 6 IT (`PaymentApi*`, `PaymentWebhook*`, `RefundApi*`, `SingleCheckoutPersistenceTest`, `PaymentMigrationTest`) | `PaymentService`, `IyzicoSignature`, `IyzicoPaymentGateway` | `IyzicoSignatureTest` & `PaymentStatusTest` need **no mocks** (pure HMAC/enum logic); mocked gateway isolates replay/refund flows. |
| `UNIT-56`–`60`, `IT-22`–`25` | `CMP-08` | `UploadServiceTest`, `BuyerInfoProviderTest`, `FareConditionsLookupTest` (5U) + 4 IT (`AdminApi*`, `AdminDeleteUser*`, `AdminRefundRetry*`, `AdminReports*`) | `UploadService`, `AdminService`, `AdminController` | `UploadServiceTest` uses JUnit `@TempDir` (no mocks) to verify real magic-byte I/O; admin ITs test RBAC & aggregates on H2. |
| `UNIT-61`–`64`, `IT-26`–`29` | `CMP-09` | `RecommenderTest`, `UserProfileTest` (2U) + 4 IT (`Recommendation*Test`, `UserPreferenceApi*`, `UserPreferenceSchemaTest`*) | `Recommender`, `RecommendationService`, `UserPreferenceService` | `RecommenderTest` & `UserProfileTest` require **no mocks** (pure cosine-similarity vector math). |
| `UNIT-65`–`67`, `IT-30`–`33` | `CMP-10` | `EmailPropertiesTest`, `ResendEmailServiceTest`, `SmtpEmailServiceTest` (3U) + 4 IT (`EmailNotificationMigrationTest`, `EmailNotificationRepositoryTest`*, `EmailNotificationSchemaTest`*, `EmailServiceIntegrationTest`*) | `ResendEmailService`, `SmtpEmailService`, `EmailNotification` | Mocked `JavaMailSender`/`RestClient` verify sync send & failure logging without Resend quota; CI Testcontainers test Postgres + Mailpit. |
| `UNIT-68`–`70`, `IT-34`–`36` | `CMP-11` | `ReviewServiceTest`, `GlobalExceptionHandlerProviderTest` (3U) + 3 IT (`ReviewApiIntegrationTest`, `ReviewMigrationTest`, `TravelPlatformApplicationTests`) | `ReviewService`, `ReviewController`, `GlobalExceptionHandler` | Mocked booking/review repositories isolate `COMPLETED` booking and one-review-per-target constraints. |
| `UNIT-71`–`141` | `CMP-12` | 71 Vitest/RTL suites across `api/`, `auth/`, `components/`, `lib/`, and all `pages/*` modules | All React pages, shell components, hooks, API wrappers | `vi.stubGlobal('fetch')` and `MemoryRouter` isolate UI rendering, state, and keyboard accessibility in jsdom without network calls. |

*\*5 Docker/Testcontainers suites (28 tests) blocked on local Windows host without Docker; executed in GitHub Actions `backend-ci.yml`.*

#### 2.4.3 Testing Tools

Table 2.7 summarizes the testing, coverage, static-analysis, browser, and benchmarking toolchain.

| Category | Tools & Versions | Purpose |
|---|---|---|
| Unit & Integration | JUnit 5, Mockito, AssertJ, Spring Boot Test 3.3.4, H2, Testcontainers 1.21.4; Vitest 5.1.2, RTL 16.3.3, jsdom 29.1 | Execute 935 backend + 456 frontend automated tests and Flyway checks |
| Coverage & Mutation | JaCoCo 0.8.12, `@vitest/coverage-v8` 5.1.2, PITest 1.17.1 (`pitest-junit5-plugin` 1.2.1) | Measure line/branch/complexity coverage (`NFR-11`) and mutation strength |
| SAST, Lint & SCA | SpotBugs 4.8.6 + FindSecBugs 1.13.0, ESLint 10.16, TypeScript 6.0.3, `npm audit`, OSV.dev API | Java security patterns, frontend lint/types, dependency CVE & secret scans |
| E2E, A11y & Perf | Playwright 1.51.1 (Chromium 161), `@axe-core/playwright` 4.10.2, Google Lighthouse, Node 22 live harnesses | Live Desktop/Mobile E2E, WCAG 2.1 AA, OWASP API/headers, Core Web Vitals, load/stress |

---

## 3. Additional Tests (Plan)

### 3.1 Security Testing

Security testing upgrades legacy server scans (such as Nikto) into a four-layer defensive audit covering `NFR-01`–`NFR-04`, `NFR-13`, and the OWASP API Security Top 10:

1. **SAST & Hygiene (`SEC-SAST-01`, `SEC-HYG-01`):** SpotBugs + FindSecBugs (`effort=Max, threshold=Low`), ESLint/TypeScript, and tracked-file secret/Dockerfile scan. *Pass:* 0 HIGH security bugs, 0 tracked `.env` files, no leaked secrets/PANs.
2. **SCA (`SEC-SCA-BE`, `SEC-SCA-FE`):** OSV.dev CVE lookup across all runtime Maven JARs and `npm audit` on frontend dependencies. *Pass:* 0 Critical/High production advisories.
3. **Live TLS, Headers, CORS & Exposure (`SEC-TLS-*`, `SEC-HTTPS-*`, `SEC-HDR-*`, `SEC-CORS-01`, `SEC-EXP-*`, `SEC-PRIV-*` — 24 checks):** Verify TLS 1.2+/1.3, HTTP→HTTPS redirects, `HSTS`, `CSP`, `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, untrusted-origin CORS policy, sensitive path blocking (`/h2-console/`, `/.env`, `/.git/config`, `/actuator/env`), and zero tracking cookies (`NFR-13`). *Pass:* All transport, header, CORS, privacy, and blocking checks satisfied.
4. **Live OWASP API Compliance (`SEC-API1-*`, `API2-*`, `API3-*`, `API5-*`, `SEC-UPLOAD-01`, `SEC-WEBHOOK-01` — 25 checks):** Using `test@testing.com` (`ROLE_USER`), verify BOLA isolation (`FR-05`), missing/malformed/`alg:none`/tampered JWT rejection (`401`), absence of `passwordHash`/card fields (`NFR-01`, `NFR-03`), Guest (`401`) & `ROLE_USER` (`403`) blocking across 8 admin endpoints (`NFR-02`), magic-byte upload rejection (`400`), and unsigned webhook rejection (`401`).

### 3.2 Performance Testing

- **Lighthouse Core Web Vitals (`PERF-LH-01`–`08`):** Audit `/`, `/search`, `/packages`, `/flights` live on Desktop (`1440×900`) and Mobile. *Pass:* Performance ≥ 90, Accessibility ≥ 95, Best Practices ≥ 95, LCP ≤ 2,500 ms, CLS ≤ 0.10.
- **Bundle Budget (`PERF-BND-01`):** Isolated `vite build` measuring raw/gzipped assets. *Pass:* Every JS chunk ≤ 250 KB gzipped.
- **Travel API Caching (`PERF-CACHE-01`, `02`, `NFR-06`):** 1 fresh search + 3 immediate repeats on flights (`IST→LHR`, `2027-07-10`) and hotels (`Istanbul`, `2027-07-10..13`). *Pass:* Repeats show clear cache-hit latency speedup without extra upstream calls.
- **Accessibility (`A11Y-01`–`20`, `NFR-07`):** `@axe-core/playwright` WCAG 2.1 A/AA across 10 live routes × Desktop & Mobile. *Pass:* 0 Critical/Serious violations per scan.

### 3.3 Load/Stress Testing

Benchmarks target live `https://api.bohemian-software.online` (Render Free: 512 MB RAM, SerialGC, 40 Tomcat threads, HikariCP max 5 connections + Neon PostgreSQL) with read-only/cached traffic (0 emails, 0 DB writes):

- **Demo Load (`LOAD-NFR05`, `NFR-05`):** 20 VUs for 60s across 30% `/packages`, 20% cached `/flights/search`, 20% cached `/hotels/search`, 15% auth `/bookings`, 15% `/landing/slides` & `/flights/airports`. *Pass:* `p95 ≤ 2,000 ms`, errors `< 1%`.
- **Stepped Stress (`STRESS-01`):** `10 → 20 → 40 → 60 VUs` (20s/step) on DB-backed routes (`/packages`, `/bookings`, `/landing/slides`), with safety circuit-breaker (abort if 5xx > 25% or `p95 > 15s`). *Pass:* `< 1%` errors and graceful saturation.
- **Spike & Recovery (`SPIKE-01`):** `5 VUs (15s) → 40 VUs (20s) → 5 VUs (15s)`. *Pass:* `< 1%` errors and post-spike latency returning within 15% of baseline.

### 3.4 User Acceptance Testing

- **External Usability (`UAT-01`–`03`, `NFR-07`):** Three non-team testers complete search→plan→booking walkthroughs on desktop and phone plus SUS questionnaire (target SUS ≥ 75).
- **Admin Walkthrough (`UAT-04`, `FR-36`–`41`, `FR-62`):** Full rehearsal of `SC-06`, `SC-09`, `SC-10`, `SC-13` with an `ADMIN` account on live.
- **Backup & Restore Drill (`OPS-BACKUP-01`, `FR-50`, `NFR-10`):** Restore a scheduled Neon PostgreSQL backup into a clean DB and verify row counts and `/api/v1/health`.

---

## 4. Test Results

### 4.1 Implementation Summary and Test Coverage

**Build:** Frozen `main` commit `b97b831` (2026-12-24 23:46:52 +03:00)  
**Test environment:** Windows 11 host (Java 17, Maven 3.10, Node 22, Playwright Chromium 161) for isolated white-box/static checks; live cloud (`bohemian-software.online` + `api.bohemian-software.online`, Render Free Frankfurt + Neon PostgreSQL `eu-central-1`, `HOTEL_PROVIDER=mock`, `FLIGHT_PROVIDER=duffel` cached, account `test@testing.com`) for all live runs.  
**Execution period and tester(s):** 2026-12-27 · Group Bohemian Software automated QA harness (`testing/`).

Table 4.1 counts each distinct test ID exactly once by its latest status on build `b97b831`. The 28 blocked integration tests are the 5 Docker/Testcontainers suites unavailable on the Docker-less local Windows host (they execute in GitHub Actions `backend-ci.yml`). The 5 manual UAT/backup drills are reported honestly as **Not run**.

| Test group | Planned | Implemented | Passed | Failed | Blocked | Not run |
|---|---:|---:|---:|---:|---:|---:|
| Integration (`IT-01`–`36`) | 264 | 264 | 236 | 0 | 28 | 0 |
| Black box (`CT-01`–`02`, `BB-01`–`35`, `E2E-01`–`05`) | 47 | 47 | 45 | 2 | 0 | 0 |
| Unit (`UNIT-01`–`141`: 699 BE + 456 FE) | 1,155 | 1,155 | 1,155 | 0 | 0 | 0 |
| Additional tests (Sec, A11y, Perf, Load, UAT/Ops) | 92 | 92 | 66 | 21 | 0 | 5 |
| **Total** | **1,558** | **1,558** | **1,502** | **23** | **28** | **5** |

**Coverage method:** Option 1 — Code Coverage Using a Test Tool (plus targeted PITest mutation analysis).

#### Option 1 — Code Coverage Using a Test Tool

**Tool, version, and command:**
- Backend: JaCoCo `0.8.12` (`mvn --batch-mode test -Dspring.profiles.active=test -Dtest=!EmailNotificationRepositoryTest,!EmailNotificationSchemaTest,!PasswordResetSchemaTest,!UserPreferenceSchemaTest,!EmailServiceIntegrationTest`) and PITest `1.17.1` (`mvn org.pitest:pitest-maven:mutationCoverage`).
- Frontend: `@vitest/coverage-v8` `5.1.2` (`npx vitest run --coverage --testTimeout=20000`).

**Metric and scope:** Primary metric is **Line Coverage** (Instruction, Statement, Branch, and Function metrics also reported). Backend covers all 265 compiled classes under `com.travelplatform.*`; frontend covers all `src/**/*.{ts,tsx}` excluding `src/test/**`, `**/*.test.*`, `src/main.tsx`, and `src/vite-env.d.ts`.

**Code coverage (%) = covered lines ÷ total measurable lines × 100**

- **Backend Line Coverage:** `4,779 ÷ 5,227 × 100` = **91.43%** *(Instruction: 90.63%, Branch: 73.17% [1,901/2,598], Method: 91.30%, Class: 96.98%)*
- **Frontend Line Coverage:** `4,005 ÷ 4,899 × 100` = **81.75%** *(Statements: 79.56%, Branches: 71.86% [4,288/5,967], Functions: 78.79%)*
- **Combined Line Coverage:** `(4,779 + 4,005) ÷ (5,227 + 4,899) × 100 = 8,784 ÷ 10,126 × 100` = **86.75%**

Table 4.2 details per-package backend and per-module frontend coverage (`NFR-11`).

| Backend Package | Line % | Branch % | Complexity (Cov/Tot) | Frontend Module | Line % | Branch % | Files |
|---|---:|---:|---:|---|---:|---:|---:|
| `service.recommendation` | 98.71% | 85.88% | 155 / 179 | `pages/search`, `router.tsx` | 100.00% | 100.00% | 2 |
| `service.email` | 100.00% | 79.17% | 48 / 53 | `pages/payments` | 96.67% | 85.71% | 3 |
| `repository`, `dto.response` | 98.04% | 66.67% | 55 / 59 | `pages/recommendations` | 96.55% | 88.89% | 1 |
| `service.pricing` | 97.06% | 70.59% | 41 / 62 | `pages/reviews` | 96.10% | 92.22% | 1 |
| `mapper` | 96.64% | 80.50% | 129 / 168 | `pages/bookings` | 94.78% | 85.32% | 8 |
| `entity` (+ `common`, `enums`) | 94.68% | 82.26% | 66 / 79 | `pages/landing` | 93.51% | 82.78% | 3 |
| `dto.request` | 92.86% | 64.29% | 30 / 42 | `pages/packages` | 91.10% | 82.71% | 10 |
| `service` (core) | 91.78% | 73.64% | 828 / 1,218 | `pages/flights`, `hotels` | 89.90% | 73.17% | 20 |
| `service.gateway` (+ `model`) | 87.91% | 68.79% | 302 / 463 | `auth`, `pages` (root) | 87.08% | 80.60% | 16 |
| `controller` | 83.57% | 75.00% | 69 / 86 | `pages/admin`, `api` | 80.62% | 76.86% | 32 |
| `config`, `exception` | 83.00% | 48.55% | 87 / 112 | `pages/trips`, `components` | 69.25% | 59.10% | 60 |
| `aspect`, root app | 60.00% | — | 4 / 6 | `pages/plan` (`SavedPackagePage` 0%) | 65.22% | 46.47% | 9 |
| **Backend Total (265 classes)** | **91.43%** | **73.17%** | **1,814 / 2,527** | **Frontend Total (181 files)** | **81.75%** | **71.86%** | **181** |

*Hotspots & mutation strength:* Lowest backend coverage occurs in `LandingSlideService` (0%), `BookingAvailabilityChecker` (26.7%), and `LiteApiHotelProvider` (54.7%); highest complexity lies in `PackageService` (196), `HotelService` (153), and `LiteApiMapper` (119). Lowest frontend unit coverage occurs in `LoginPage.tsx` (0%), `SavedPackagePage.tsx` (0%), and `TripSummary.tsx` (16.3%). **PITest** mutated 5 core backend classes (93% line-covered), generating **179 mutants** and killing **130** (**72.63% mutation score**, **82% test strength**): `JwtUtils` 100% (9/9), `BookingPriceResolver` 100% (3/3), `Recommender` 86.5% (90/104), `BookingTransitioner` 70% (7/10), `UploadService` 39.6% (21/53). Only **15%** (2/13) of `ConditionalsBoundaryMutator` mutants died, demonstrating why boundary-value testing complements line coverage.

### 4.2 Test Execution Results

Table 4.3 summarizes observed runs for Unit, Integration, Black-Box, and E2E suites. Raw logs live in `testing/results/stage1-whitebox/` through `stage4-e2e/`.

| Run ID | Test ID(s) | Expected Result | Actual Result | Status | Evidence / Defect |
|---|---|---|---|---|---|
| `RUN-01` | `UNIT-01`–`70` (699 BE tests) | All 699 pass | 699 passed, 0 failed (4m 34s with IT) | **Passed** | `stage1-whitebox/summary.md` |
| `RUN-02` | `UNIT-71`–`141` (456 FE tests) | All 456 pass | 456 passed, 0 failed (71 files, 3m 28s) | **Passed** | `stage1-whitebox/summary.md` |
| `RUN-03` | `IT-01`–`36` (236 local IT) | All 236 pass | 236 passed, 0 failed | **Passed** | `stage1-whitebox/summary.json` |
| `RUN-04` | `IT-03`, `29`, `31`–`33` (28 Docker IT) | Postgres + Mailpit ITs pass | Blocked locally (no Docker daemon on Windows) | **Blocked** | `DEF-10` (runs in CI) |
| `RUN-05` | `CT-01` | `/v3/api-docs` returns live spec | `200 OK` (77 ops; server URL `http://localhost:10000`, cold 30.4s) | **Passed** | `stage3-blackbox/summary.md`, `DEF-05` |
| `RUN-06` | `CT-02` | `openapi.yaml` matches live API | 52 static vs 77 live ops (**25 missing**); stale Render URL | **Failed** | `DEF-04` (`FR-61`) |
| `RUN-07` | `BB-01`–`34` (35 live BVA cases) | Valid `200`, invalid `400`/`401`/`404`, ISO UTC | 35 / 35 passed (0 emails, 0 persisted invalid rows, `EUR` only) | **Passed** | `stage3-blackbox/summary.md` |
| `RUN-08` | `BB-35` | Unknown API path returns `404` | Returned `HTTP 500 Internal Server Error` | **Failed** | `DEF-06` (`FR-60`) |
| `RUN-09` | `E2E-01`–`05` (5 Desktop + 4 Mobile) | All 9 pass; 0 console/5xx/overflow | 9 / 9 passed (56.9s); 0 runtime issues; 16 screenshots; temp trip deleted | **Passed** | `stage4-e2e/summary.md` |

*Retest note:* Initial Playwright run `RUN-09a` failed `E2E-05` on a strict-mode selector matching both the trip `<h2>` and `"Open <trip>"` link (test-script issue, not an app bug); tightening to `getByRole('heading')` passed 9/9 in `RUN-09`.

**Failures, blockers, and consolidated defect register:** Because build `b97b831` is under code freeze, all 10 defects in Table 4.4 remain **Open** (pending post-freeze fixes and retests).

| Defect ID | Affected Test ID(s) | Severity | Observed Problem and Impact | Corrective Action | Status |
|---|---|---|---|---|---|
| `DEF-01` | `SEC-API1-01` | **HIGH** | `ROLE_USER` calling `GET /api/v1/users` received `200 OK` with all 18 user records (`UserController` lacks `ADMIN` guard; violates `FR-05`, OWASP API1 BOLA). | Restrict `UserController.getAllUsers()` and `getUserById()` to `@PreAuthorize("hasRole('ADMIN')")` (or owner). | Open (Freeze) |
| `DEF-02` | `SEC-CORS-01` | **HIGH** | API reflects arbitrary `Origin` with `Access-Control-Allow-Credentials: true` (`SecurityConfig` uses `allowedOriginPatterns("*")` + credentials; OWASP A05). | Restrict `app.cors.allowed-origins` to `https://bohemian-software.online` (and localhost in dev). | Open (Freeze) |
| `DEF-03` | `SEC-SCA-BE` | **HIGH** | OSV.dev scan of 91 Maven JARs flagged **106 advisories** (incl. Critical/High `CVE-2026-59414`, `CVE-2025-24813`, `CVE-2026-43515`) from Spring Boot `3.3.4` / Tomcat `10.1.30`. | Upgrade `spring-boot-starter-parent` to latest patched 3.3.x / 3.5.x release. | Open (Freeze) |
| `DEF-04` | `CT-02` | **MEDIUM** | Static `openapi.yaml` misses 25 of 77 live endpoints (payments, reviews, slides, uploads, admin) and points to old Render URL (`FR-61`). | Sync `openapi.yaml` from `/v3/api-docs` and add CI OpenAPI diff gate. | Open (Freeze) |
| `DEF-05` | `CT-01` | **LOW** | Live `/v3/api-docs` advertises `http://localhost:10000` (missing Render `OPENAPI_SERVER_URL`); cold gen took 30.4s. | Set `OPENAPI_SERVER_URL=https://api.bohemian-software.online` on Render. | Open (Freeze) |
| `DEF-06` | `BB-35` | **MEDIUM** | Unknown API paths return `500` instead of `404` (`NoResourceFoundException` falls into generic `Exception` handler; `FR-60`). | Add `@ExceptionHandler(NoResourceFoundException.class)` returning `404`. | Open (Freeze) |
| `DEF-07` | `LOAD-NFR05` | **HIGH** | At 20 VUs, overall `p95 = 5,045 ms` (fails `NFR-05 ≤ 2,000 ms`). `GET /packages` (`5,687 ms`) starves HikariCP's 5-connection pool, queueing even `/landing/slides` (`4,454 ms`). | Cache public `/packages` & `/landing/slides`, optimize `PackageService` queries, and tune HikariCP. | Open (Freeze) |
| `DEF-08` | `PERF-LH-01`, `03`, `05`, `07`, `BND-01` | **MEDIUM** | Desktop `/packages` CLS = `0.841`; Mobile LCP = `4.22s` (`/`) & `4.44s` (`/packages`); `maplibre-gl` = `264.3 KB` gzip (> 250 KB budget). | Reserve card heights on `/packages`, compress images (WebP/AVIF), and `React.lazy` split map/routes. | Open (Freeze) |
| `DEF-09` | `A11Y-03`, `13`, `SEC-HDR-*`, `HYG-01` | **LOW–MED** | 6 Serious `color-contrast` nodes on `/packages` strikethrough prices; missing CSP/HSTS(FE)/Permissions-Policy headers; `README.md:75` exposes Neon hostname & `docker-compose.yml:51` embeds default `JWT_SECRET`; `POST /packages` validates body before `@PreAuthorize`. | Darken strikethrough price token (`≥ 4.5:1`), add headers, redact README hostname, enforce URL-level `/packages` write RBAC. | Open (Freeze) |
| `DEF-10` | `RUN-04`, `UAT-01`–`04`, `OPS-BACKUP-01` | **BLOCKED** | 28 Testcontainers ITs blocked locally (no Docker); 3-tester usability (`NFR-07`) and DB restore drill (`NFR-10`) not yet manually run. | Verify Testcontainers in GitHub Actions CI; execute manual UAT & Neon restore drill. | Pending |

### 4.3 Additional Test Results

All automated additional suites ran against frozen build `b97b831` and live URLs (counted once in Table 4.1).

#### 4.3.1 Security Testing Results (`RUN-10`–`RUN-11`)

- **SAST, SCA & Hygiene (`RUN-10`):** ESLint and `tsc --noEmit` passed with 0 errors. SpotBugs 4.8.6 + FindSecBugs 1.13.0 reported **0 HIGH**, 278 MEDIUM (254 benign Lombok/Spring `EI_EXPOSE_REP*`), and 169 LOW alerts. Two MEDIUM `SQL_INJECTION_SPRING_JDBC` alerts (`PackageService.java:564`, `TripService.java:361`) were triaged as defense-in-depth (parameterized `id`, internal constant `tableName`). OSV.dev flagged **106 Maven advisories** (`DEF-03`); `npm audit` found 2 transitive dev advisories (`cross-spawn` High, `minimatch` Low). Zero `.env` files are tracked; Dockerfile uses multi-stage non-root builds (`README.md:75` & `docker-compose.yml:51` flagged under `DEF-09`). Flyway audit confirmed 36 migrations, 27 tables, 28 indexes, 33 FKs, 50 `CHECK` constraints, and `open-in-view: false` in prod.
- **Live Security Audit (`RUN-11`, 39 / 49 passed, 0 Critical):** Both domains enforce **TLS 1.3** (`TLS_AES_256_GCM_SHA384`, Google Trust Services, 51d valid) with `301` HTTPS redirects (`NFR-04`) and **0 tracking cookies** (`NFR-13`). Missing, malformed, `alg:none`, and signature-tampered JWTs returned `401`; `/users/me` leaked no secrets/cards; disguised `.txt`-as-`.jpg` upload returned `400`; unsigned webhook returned `401`; all `/api/v1/admin/*` routes returned `401` (guest) / `403` (`ROLE_USER`). Failures were `DEF-01` (BOLA), `DEF-02` (CORS), `POST /packages` validation-before-RBAC, and 7 missing headers (Table 4.5).

| Security Header | Frontend (`bohemian-software.online`) | Backend (`api.bohemian-software.online`) |
|---|---|---|
| `Strict-Transport-Security` | **MISSING** (Medium) | `max-age=31536000 ; includeSubDomains` (Pass) |
| `Content-Security-Policy` | **MISSING** (Medium) | **MISSING** (Medium) |
| `X-Content-Type-Options` | `nosniff` (Pass) | `nosniff` (Pass) |
| `X-Frame-Options` | **MISSING** (Low) | `SAMEORIGIN` (Pass) |
| `Referrer-Policy` | `strict-origin-when-cross-origin` (Pass) | **MISSING** (Low) |
| `Permissions-Policy` | **MISSING** (Low) | **MISSING** (Low) |
| `Set-Cookie` (`NFR-13`) | None (Pass) | None (Pass) |

#### 4.3.2 Accessibility, Core Web Vitals & Bundle Results (`RUN-12`–`RUN-14`)

- **WCAG 2.1 AA (`RUN-12`, `A11Y-01`–`20`):** **18 / 20** live scans had **0 violations** (0 Critical, 0 Moderate, 0 Minor). Only `/packages` (Desktop & Mobile) flagged 1 rule / 3 Serious nodes (`color-contrast`, WCAG 1.4.3) on muted strikethrough prices (`s[aria-label="Was 400 EUR"]`).
- **Lighthouse & Bundle (`RUN-13`–`14`, Table 4.6):** Every route achieved **100 Best Practices** and **95–100 Accessibility**; Mobile `/search` hit **100 Performance**. Bottlenecks are Desktop `/packages` `CLS = 0.841`, Mobile LCP > 4s on `/` & `/packages` (~2.1 MB transfer), and `maplibre-gl` (`264.3 KB` gzip > 250 KB budget; total JS 687.4 KB gzip).

| Test ID | Form Factor & Route | Perf | A11y | BP | SEO | LCP (ms) | TBT (ms) | CLS | Transfer (KB) | Result |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| `PERF-LH-01` | Desktop `/` | 94 | 100 | 100 | 92 | 1,015 | 0 | 0.123 | 2,080 | **Fail** (CLS) |
| `PERF-LH-02` | Desktop `/search` | 99 | 100 | 100 | 91 | 390 | 0 | 0.074 | 427 | **Pass** |
| `PERF-LH-03` | Desktop `/packages` | 74 | 95 | 100 | 92 | 1,115 | 0 | **0.841** | 2,219 | **Fail** (Perf/CLS) |
| `PERF-LH-04` | Desktop `/flights` | 98 | 100 | 100 | 91 | 1,089 | 12 | 0.000 | 427 | **Pass** |
| `PERF-LH-05` | Mobile `/` | 81 | 100 | 100 | 92 | **4,218** | 261 | 0.000 | 2,077 | **Fail** (LCP) |
| `PERF-LH-06` | Mobile `/search` | 100 | 100 | 100 | 91 | 1,145 | 55 | 0.001 | 427 | **Pass** |
| `PERF-LH-07` | Mobile `/packages` | 81 | 95 | 100 | 92 | **4,436** | 196 | 0.000 | 2,219 | **Fail** (LCP) |
| `PERF-LH-08` | Mobile `/flights` | 91 | 100 | 100 | 91 | 3,386 | 110 | 0.000 | 427 | **Pass** |

#### 4.3.3 Live Backend Cache, Load (`NFR-05`), Stress & Spike Results (`RUN-15`–`RUN-18`)

Across **1,637 live requests**, the backend sustained a **0.00% error rate** (0 `5xx`, 0 timeouts).

- **Cache (`RUN-15`, `NFR-06` — PASS):** Flights (`IST→LHR`) dropped from **2,095 ms** (miss) to **166 ms** avg hit (**12.61× speedup**); mock hotels responded in **297 ms → 269 ms**.
- **20-VU Load (`RUN-16`, `LOAD-NFR05` — FAIL):** Table 4.7 shows overall `p95 = 5,045 ms` (> 2,000 ms). Non-DB endpoints (`flights/search` cached `543 ms`, `airports` `736 ms`) passed easily, while every DB-backed endpoint queued behind **HikariCP's 5-connection pool** starved by `GET /packages` (`5,687 ms`).

| Endpoint (`LOAD-NFR05`, 20 VUs, 60s) | Reqs | RPS | Err % | p50 (ms) | p95 (ms) | Max (ms) | `NFR-05` (≤ 2,000 ms) |
|---|---:|---:|---:|---:|---:|---:|---|
| `GET /api/v1/flights/search` (cached) | 91 | 1.45 | 0% | 246 | **543** | 1,135 | **Pass** |
| `GET /api/v1/flights/airports` | 23 | 0.37 | 0% | 447 | **736** | 934 | **Pass** |
| `GET /api/v1/landing/slides` | 46 | 0.73 | 0% | 2,542 | **4,454** | 5,444 | **Fail** (pool queue) |
| `GET /api/v1/bookings` (auth) | 66 | 1.05 | 0% | 2,836 | **4,838** | 5,742 | **Fail** (pool queue) |
| `GET /api/v1/hotels/search` (cached) | 95 | 1.51 | 0% | 2,846 | **4,846** | 5,743 | **Fail** (pool queue) |
| `GET /api/v1/packages` | 133 | 2.11 | 0% | 4,046 | **5,687** | 6,977 | **Fail** (DB hotspot) |
| **Overall (20 VUs)** | **454** | **7.22** | **0%** | **2,744** | **5,045** | **6,977** | **Fail** |

- **Stress & Spike (`RUN-17`–`18` — PASS):** Throughput plateaued cleanly at **6.7–8.9 RPS** up to **60 VUs** with **0% errors** (Figure 4.1, Table 4.8), and spike latency recovered identically (`249 ms → 4,076 ms → 246 ms` `p50`), confirming zero connection or memory leaks.

```mermaid
xychart-beta
    title "Live Backend Stress Saturation Curve (DB-Backed Endpoints, 0% Errors)"
    x-axis ["10 VUs", "20 VUs", "40 VUs", "60 VUs"]
    y-axis "Latency (ms)" 0 --> 11000
    bar [1283, 2297, 4493, 6096]
    line [2791, 4108, 6302, 10501]
```

*Figure 4.1: Median (`p50`, bars) and 95th-percentile (`p95`, line) latencies across stepped stress concurrency levels.*

| Profile & Phase | VUs | Reqs | RPS | Err % | p50 (ms) | p95 (ms) | p99 (ms) | Max (ms) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| `STRESS-01` Steps 1–4 | 10 / 20 / 40 / 60 | 149 / 164 / 199 / 234 | 6.66 / 7.36 / 8.05 / 8.87 | 0% | 1,283 / 2,297 / 4,493 / 6,096 | 2,791 / 4,108 / 6,302 / 10,501 | 2,912 / 5,184 / 9,901 / 14,072 | 3,099 / 5,595 / 10,002 / 16,262 |
| `SPIKE-01` Pre / Peak / Recov. | 5 / 40 / 5 | 109 / 221 / 107 | 6.86 / 8.94 / 6.83 | 0% | 249 / 4,076 / 246 | 1,334 / 5,483 / 1,244 | 1,546 / 7,961 / 1,444 | 1,641 / 9,592 / 1,464 |

#### 4.3.4 User Acceptance & Operational Drills (`UAT-01`–`04`, `OPS-BACKUP-01`)

All five manual acceptance and operational checks remain **Not run** as of 2026-12-27 (Table 4.9).

| Test ID | Requirement | Procedure | Observed Evidence | Status |
|---|---|---|---|---|
| `UAT-01`–`03` | `NFR-07` | 3 external testers complete desktop & mobile walkthroughs + SUS score | *[Record feedback & mean SUS score]* | **Not run** |
| `UAT-04` | `FR-36`–`41`, `62` | Admin cloud walkthrough (`SC-06`, `09`, `10`, `13`) | *[Record admin dashboard & chart verification]* | **Not run** |
| `OPS-BACKUP-01` | `FR-50`, `NFR-10` | Restore scheduled Neon backup to clean DB & verify row counts | *[Record snapshot ID, timestamp & row counts]* | **Not run** |

#### 4.3.5 Requirements Traceability Summary (`FR-01`–`FR-62`, `NFR-01`–`NFR-14`)

Table 4.10 rolls up verification coverage across all functional and non-functional requirements.

| Requirement Group | Evidence | Status |
|---|---|---|
| `FR-01`–`06` Auth & RBAC | `UNIT-01`–`08`, `IT-01`–`03`, `BB-02`–`08`, `E2E-04`, `SEC-API1`/`2`/`5` | **Partial Fail** (`DEF-01` BOLA on `/users`) |
| `FR-07`–`23` Flights, Hotels, Packages, Trips | `UNIT-09`–`32`, `IT-04`–`10`, `BB-09`–`23`, `E2E-02`–`05`, `PERF-CACHE` | **Passed** (DB perf under `DEF-07`) |
| `FR-24`–`45` Bookings, Payments, Admin, Rec. | `UNIT-33`–`64`, `IT-11`–`29`, `BB-24`–`33`, `E2E-04`, `SEC-API5`/`WEBHOOK` | **Passed** (`UAT-04` admin UI Not run) |
| `FR-46`–`62` Platform, Emails, Reviews, Shell | `UNIT-65`–`141`, `IT-30`–`36`, `CT-01`–`02`, `BB-28`–`35`, `E2E-01`, `A11Y` | **Partial Fail** (`DEF-04`, `06`, `09`; 28 IT Blocked; `OPS-BACKUP-01` Not run) |
| `NFR-01`–`04`, `13` Security & Privacy | `SEC-*`, SAST, SCA, secret scan | **Partial Fail** (`DEF-01`–`03`, `09`; TLS 1.3 & 0 cookies Pass) |
| `NFR-05`–`06` Performance & Caching | `PERF-CACHE`, `LOAD-NFR05`, `STRESS-01`, `SPIKE-01`, `PERF-LH-*` | **`NFR-06` Pass / `NFR-05` Fail** (`DEF-07`, `DEF-08`) |
| `NFR-07`–`12`, `14` Quality & Consistency | `E2E`, `A11Y`, JaCoCo/Vitest (`NFR-11`), `BB-34` (`NFR-14`) | **Passed** except manual `UAT-01`–`03` & `OPS-BACKUP-01` Not run |

**Interpretation and next steps:** Shahrud exhibits strong functional maturity (**1,391 / 1,391** automated unit/integration tests passing, **91.43%** backend / **81.75%** frontend line coverage, **9 / 9** live E2E flows passing, **18 / 20** WCAG 2.1 AA routes clean, and **0.00%** errors across 1,637 live load/stress/spike requests). Once the code freeze lifts, remediation should proceed in three priorities: (1) **Security** — guard `GET /api/v1/users*` with `ADMIN` (`DEF-01`), lock down CORS origins (`DEF-02`), upgrade Spring Boot `3.3.4` (`DEF-03`), and redact the Neon hostname in `README.md` (`DEF-09`); (2) **Performance** — cache `/packages` and `/landing/slides` and optimize `PackageService` queries to remove HikariCP pool starvation (`DEF-07`), fix `/packages` CLS (`0.841`), and lazy-load `maplibre-gl` (`DEF-08`); (3) **Hygiene & Manual Sign-Off** — sync `openapi.yaml` (`DEF-04`), set `OPENAPI_SERVER_URL` (`DEF-05`), return `404` for unmapped routes (`DEF-06`), darken `/packages` strikethrough contrast (`DEF-09`), and complete `UAT-01`–`04` and `OPS-BACKUP-01` (`DEF-10`).
