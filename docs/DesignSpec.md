# Software Engineering — Design Specification

## Cover Page

| Field | Details |
|---|---|
| **Course** | BLG 411E Software Engineering |
| **Report name** | Design Specification |
| **Project title** | Shahrud (Travel and Tourism Planning & Booking Platform) |
| **Group name / number** | Bohemian Software |
| **Group members** | Murat Toprak — 150230010, Mehmet Berkay Balcı — 150230090, İnci Ganbarlı — 912600268, Cumali Sarı — 150230038, Anıl Tevek — 110190202, Deniz Sipahi — 150230006 |
| **Instructor** | Tolga Ovatman |
| **Submission date** | 2026-12-20 |
| **Document version** | 1.3 |
| **Based on** | Requirements Specification v1.4, Project Plan v1.4, Project Charter v1.3, Glossary v1.5, ER Diagram v1.5, code on `main` at commit 6d14962 |

---

## Change Log

This section records the changes in the Project Plan and in the earlier documents that affect this report, and the versions of this report itself. IDs for tasks (T-##), deliverables (D-##) and WBS activities (WBS-#.#) follow Project Plan v1.1, which Plan v1.2 keeps as its planning baseline.

### Versions of this report

| Version | Date | Author | Change |
|---|---|---|---|
| 0.9 | 2026-12-06 | İnci Ganbarlı | Earlier Software Design Report draft (WBS-14.4), written before most modules existed. |
| 1.0 | 2026-12-20 | İnci Ganbarlı | First release in the Design Specification template, based on Requirements Specification v1.1 and the code on `main`. |
| 1.1 | 2026-12-20 | İnci Ganbarlı | Updated to the v1.2 documents, ER Diagram v1.4 and code at commit a08b86e. |
| 1.2 | 2026-12-24 | Project team | Starting options and package costs, cancellation, booking administration, shared checkout and database-backed uploads. |
| 1.3 | 2026-12-24 | Project team | Shown-price memory, provider repricing and payment deadline changes. |

### Changes in the Project Plan and earlier documents, and their effect here

| # | Document | Change | Effect on this report |
|---|---|---|---|
| C-01 | Project Plan v1.1 → v1.2 (2026-12-20) | Product named Shahrud; packages and itineraries extended (future departures, capacity, ordered flights, hotels and activities, cover images, day text, places, photos, discount, featured, starting-country filter; trips stored by the backend, a traveler-built package saved only in the browser, bookable itinerary parts booked separately). | Title; CMP-04 and CMP-05 classes; UC-07, UC-09, UC-10 flows. |
| C-02 | Project Plan v1.2, section 7.2 | Admins can search, deactivate, reactivate and delete eligible users; deletion is blocked for admins and users with `PENDING_PAYMENT` or `CONFIRMED` bookings; finished bookings stay without the user link; admins manage landing slides. | CMP-08 classes; UC-15 alternative flow; Level 1 process 9.0. |
| C-03 | Project Plan v1.2, section 7.3 | Frontend and backend are configured separately; uploads live on backend disk without a persistent disk on Render; backup and restore unverified; static OpenAPI file to be reconciled with the controllers. | Constraints in 2.1; UC-21 notes. |
| C-04 | Project Plan v1.2, section 7.4 | WBS sizes, assignments, dates and risks stay the v1.1 baseline; the expanded scope is not re-estimated. | Task and WBS IDs unchanged; no schedule is restated here. |
| C-05 | Requirements Specification v1.1 → v1.2 | FR-37 now covers user search, deactivation and deletion; FR-47, FR-48, FR-59 and NFR-12 reworded (Compose full-stack profile, separate persistent database, migrations documented in the current ER model); one booking has one item but an itinerary may create several bookings; offers keep the provider currency; implementation supplement added. FR, NFR and UC numbers are unchanged. | All FR, NFR and UC references remain valid; UC-15 and UC-21 follow the new wording. |
| C-06 | Project Charter v1.1 → v1.2 | Providers named (Duffel, LiteAPI, mock); Resend HTTPS email; no managed-database exclusion; backup and restore are goals, not verified claims. | External components in 2.1. |
| C-07 | Glossary v1.2 → v1.3 | New terms: package departure, cover image, featured package and discount, package day and item, saved package, account deletion, uploaded image storage; "users are never deleted" removed. | Terms used in CMP-04, CMP-05 and CMP-08. |
| C-08 | Requirements Analysis v1.0 → v1.1 | Same updates as C-05; FR numbers of that report differ from the Requirements Specification, so this report uses the Requirements Specification numbering. | DFD updates in 3.3. |
| C-09 | ER Diagram v1.3 → v1.4 (2026-12-20, PR #78) | Schema documented through migration V202612200600: 25 tables, 30 foreign keys; roles through `user_roles`; flight, hotel, activity, day and departure rows per package; day text, photos, map coordinates, featured, discount and cover image; `landing_slides`; booking drafts on itinerary items; `bookings.user_id` and `status_reason` nullable; no webhook table. | Class attributes of CMP-04, 05, 06, 08 and 11; data stores D1–D8; booking-without-owner rule in UC-15. |
| C-10 | Earlier: Plan v1.0 → v1.1, Requirements Specification v1.0 → v1.1 | Deliverables changed from 8 product-level to 15 module-level (D-01 to D-15); acceptance criteria moved into each module. | Component IDs map one to one to the module deliverables. |

---

## 1. Introduction

This document specifies the design of Shahrud, the Travel and Tourism Planning & Booking Platform: a Spring Boot REST backend with PostgreSQL and a separately deployed React frontend. Travelers search and compare flights and hotels, browse packages, plan itineraries, book and pay (sandbox), receive emails and write reviews. Administrators manage offerings, moderate reviews and monitor the platform. It follows Requirements Specification v1.4 (FR-01 to FR-62, NFR-01 to NFR-14, UC-01 to UC-23) and the task, deliverable and WBS numbering of Project Plan v1.1, retained in later revisions. Section 2 gives the architecture and components, Section 3 the classes, the sequence diagrams of every use case and the DFDs. The design describes the code on `main`; where the code is behind the design, the text says so.

---

## 2. System Architecture

### 2.1 System Architecture Diagram

```mermaid
flowchart LR
    User["Guest / Traveler / Admin"]
    subgraph System["Travel Platform"]
        FE["React frontend (Vite, TypeScript)"]
        BE["Spring Boot backend (REST /api/v1)"]
        DB[("PostgreSQL")]
        UP[("Uploaded pictures in database")]
    end
    TA["Travel APIs: Duffel flights, LiteAPI hotels"]
    PG["Payment gateway: iyzico sandbox"]
    EM["Email provider: Resend / SMTP (Mailpit)"]
    User -->|User actions| FE
    FE -->|HTTPS JSON + JWT| BE
    BE -->|JSON responses| FE
    BE <-->|JPA / Flyway| DB
    BE <-->|Image files| UP
    BE <-->|Offer search| TA
    BE <-->|Checkout, callback and webhook| PG
    BE -->|Transactional emails| EM
    User -.->|Hosted checkout page| PG
```

#### Internal Components

- **React frontend:** pages (hotels, flights, packages, trips, bookings, payments, reviews, admin), shared components, map components for routes and stops, route guards and an API client; it holds the JWT and never talks to external services except the hosted checkout redirect.
- **Spring Boot backend:** the only entry point to data and to external services; layered as controller → service → repository, with gateway interfaces for external systems.
- **PostgreSQL:** the single database, built from Flyway migrations (FR-59).
- **Data model:** ER Diagram v1.5 describes the migrations and includes current figures; later migrations still require clean PostgreSQL validation.
- **Uploaded images:** new pictures are stored by `UploadService` in `uploaded_pictures` and served under `/uploads`; persistence depends on the configured database.

#### External Components

- **Travel APIs** (Duffel, LiteAPI), reached only through `FlightProvider` and `HotelProvider`; mock providers exist for tests and fallback.
- **iyzico sandbox**, reached through `PaymentGateway`; it hosts the card form, so card data never reaches us (NFR-03).
- **Email provider** (Resend over HTTPS in deployment, SMTP/Mailpit locally).

**System architecture notes:** The browser calls the backend over HTTPS; the backend answers with JSON. Only the backend reads or writes the database (inside its boundary, same deployment). The backend calls the travel APIs for offers, calls iyzico to open a checkout and to retrieve its result, and sends emails. The traveler is redirected to the gateway page and returns to the frontend. Frontend and backend are deployed separately (the checked-in `render.yaml` deploys the backend to Render from `main`; the frontend is served from its own address).

**Architectural decisions and constraints:**
- *Modular monolith* (one package per module) instead of microservices: out of scope in the plan, easier to test and deploy (NFR-11, NFR-12).
- *Stateless JWT security* with role checks in `SecurityConfig` and `JwtAuthenticationFilter` (NFR-02); passwords are salted hashes (NFR-01).
- *Provider interfaces* with mock implementations give fallback data when a free-tier API fails or is rate-limited (FR-11, NFR-08); `ProviderRateLimiter` and short caching respect quotas (NFR-06).
- *Gateway result verification:* the browser callback or an authenticated gateway webhook can initiate settlement; the backend retrieves the result from the gateway. Repeated notifications are handled idempotently (FR-31, FR-32, NFR-09).
- *Assumptions:* free-tier travel APIs, sandbox payments only, UTC instants (NFR-14); offers carry the provider currency and package currency must equal the configured one.
- *Known limitations:* the static `openapi.yaml` needs reconciliation with the controllers; consult generated Swagger for current endpoints. Database persistence, backup and restore, and live-provider behavior need deployment verification. Database-backed uploads are subject to configured size limits.

### 2.2 Component (Package) Diagram

```mermaid
flowchart TB
    FE["CMP-12 Frontend shell and pages"]
    subgraph Backend["Backend App"]
        API["Controllers + SecurityConfig + GlobalExceptionHandler"]
        C1["CMP-01 Accounts and Auth"]
        C2["CMP-02 Flights"]
        C3["CMP-03 Hotels"]
        C4["CMP-04 Packages"]
        C5["CMP-05 Itinerary"]
        C6["CMP-06 Booking"]
        C7["CMP-07 Payment"]
        C8["CMP-08 Admin"]
        C9["CMP-09 Recommendation"]
        C10["CMP-10 Email"]
        C11["CMP-11 Reviews"]
    end
    DB[("PostgreSQL")]
    TA["Travel APIs"]
    PG["iyzico"]
    EM["Email provider"]
    FE -->|Requests| API
    API --> C1 & C2 & C3 & C4 & C5 & C6 & C7 & C8 & C9 & C11
    C2 -.-> TA
    C3 -.-> TA
    C7 -.-> PG
    C10 -.-> EM
    C1 -.->|account email| C10
    C7 -.->|confirm| C6
    C7 -.->|send| C10
    C6 -.->|ensureStored| C3
    C6 -.->|send| C10
    C8 -.->|retry refund| C7
    C9 -.-> C3
    C9 -.-> C4
    C11 -.->|completed bookings| C6
    C1 & C3 & C4 & C5 & C6 & C7 & C8 & C9 & C11 -.-> DB
```

**Component diagram notes:** Controllers are the single entry point and call one service per module. Solid arrows are requests, dotted arrows are dependencies. Modules never read each other's tables except through the services named on the arrows.

#### Component and Service Responsibilities

| ID | Component | Main classes | Responsibility (inputs → outputs) | Tasks / FR |
|---|---|---|---|---|
| CMP-01 | Accounts and Auth | `AuthService`, `UserService`, `JwtUtils`, `JwtAuthenticationFilter` | credentials, profile data → JWT, profile; password reset | T-01 / FR-01–06 |
| CMP-02 | Flights | `FlightService`, `FlightProvider` (Duffel, Mock) | search criteria → offers, detail, fallback | T-02 / FR-07–11 |
| CMP-03 | Hotels | `HotelService`, `HotelProvider` (LiteAPI, Mock) | city, dates, filters → hotels, rooms; stores hotels used in bookings | T-03 / FR-11–15 |
| CMP-04 | Packages | `PackageService`, `PackageCapacityService`, `AirportCountries` | queries, starting country, admin edits → active packages with a future departure; capacity | T-04 / FR-16–18 |
| CMP-05 | Itinerary | `TripService` | trip data → days, items (add, update, reorder, remove), booking drafts; owner-only | T-05 / FR-19–23 |
| CMP-06 | Booking | `BookingService`, `BookingTransitioner`, `BookingAvailabilityChecker`, `BookingScheduler` | item reference → booking with price snapshot, status and status reason | T-06 / FR-24–29 |
| CMP-07 | Payment | `PaymentService`, `PaymentGateway` (iyzico, Mock) | booking id, gateway token → payment, receipt, refund | T-07 / FR-30–35 |
| CMP-08 | Admin and content | `AdminService`, `LandingSlideService`, `UploadService` | admin requests → user search, deactivation, deletion, lists, statistics, offerings, landing slides, image files | T-08 / FR-36–41 |
| CMP-09 | Recommendation | `RecommendationService`, `Recommender`, `UserPreferenceService` | preferences, history → ranked hotels, packages | T-09 / FR-42–45 |
| CMP-10 | Email | `EmailService` (Resend, SMTP), `EmailTemplates` | event data → sent email, `email_notification` record | T-11 / FR-51–54 |
| CMP-11 | Reviews | `ReviewService` | review data → review, average rating | T-12 / FR-40, 55–57 |
| CMP-12 | Frontend | `router`, `AuthProvider`, `ProtectedRoute`, `RoleRoute`, shared components, `RouteMap`, `StopsMap`, `api/client` | user actions → REST calls, pages | T-13 / FR-58 |

Platform items (REST docs, Docker, CI/CD, backups: FR-46–50) are configuration, not components: `OpenApiConfig`, `docker-compose.yml`, two GitHub Actions workflows, `render.yaml`.

---

## 3. Low Level Design

### 3.1 Class Diagrams

One diagram per component. Visibility: `+` public. Controllers are named in the matrix of 3.2.1.

**CMP-01 Accounts and Auth**
```mermaid
classDiagram
    class AuthService{+register(RegisterRequest) AuthResponse
    +login(LoginRequest) AuthResponse
    +requestPasswordReset(ForgotPasswordRequest) void
    +resetPassword(ResetPasswordRequest) void}
    class UserService{+getCurrentUserProfile() UserResponse
    +updateCurrentUserProfile(UpdateProfileRequest) UserResponse}
    class JwtUtils{+generateToken(String, List~String~) String
    +validateToken(String) boolean
    +getEmailFromToken(String) String}
    class User{-Long id
    -String email
    -String passwordHash
    -boolean active}
    class Role{-RoleType name}
    class PasswordResetToken{-String tokenHash
    -Instant expiresAt}
    AuthService --> UserService
    AuthService --> JwtUtils
    AuthService ..> EmailService
    User "*" -- "1..*" Role
    User "1" -- "*" PasswordResetToken
```
`AuthService` owns registration, login and reset; roles `USER`/`ADMIN` are stored in `Role`; reset tokens are stored hashed with an expiry.

**CMP-02 Flights**
```mermaid
classDiagram
    class FlightService{+search(FlightSearchRequest) FlightSearchResponse
    +getOffer(String, int, int, int) FlightOfferResponse}
    class FlightProvider{<<interface>>
    +search(FlightSearchCriteria) List~FlightOffer~
    +getOffer(String) Optional~FlightOffer~}
    class DuffelFlightProvider
    class MockFlightProvider
    class ProviderRateLimiter{+acquire() void}
    FlightService --> FlightProvider
    FlightProvider <|.. DuffelFlightProvider
    FlightProvider <|.. MockFlightProvider
    DuffelFlightProvider --> ProviderRateLimiter
```
`FlightService` filters and sorts results and switches to the mock provider when `ProviderUnavailableException` or `ProviderRateLimitException` is raised.

**CMP-03 Hotels**
```mermaid
classDiagram
    class HotelService{+search(HotelSearchRequest) HotelSearchResponse
    +getStoredHotel(Long) HotelSummaryResponse
    +ensureStored(HotelOffer, Short) Hotel}
    class HotelProvider{<<interface>>
    +searchByCity(HotelSearchQuery) List~HotelOffer~
    +findRoomOffers(String, HotelSearchQuery) List~HotelOffer~}
    class LiteApiHotelProvider
    class MockHotelProvider
    class Hotel{-Long id
    -String source
    -String externalId
    -Short priceLevel}
    class Amenity{-String code}
    HotelService --> HotelProvider
    HotelProvider <|.. LiteApiHotelProvider
    HotelProvider <|.. MockHotelProvider
    HotelService --> Hotel
    Hotel "*" -- "*" Amenity
```

**CMP-04 Packages**
```mermaid
classDiagram
    class PackageService{+search(String, String) List~PackageResponse~
    +getById(Long) PackageResponse
    +create(PackageRequest) PackageResponse
    +update(Long, PackageRequest) PackageResponse
    +delete(Long) void}
    class PackageCapacityService{+saveIfSeatsLeft(Booking) Booking
    +addRemainingSeats(Long, List) void}
    class TravelPackage{-Long id
    -String destination
    -String coverImageUrl
    -BigDecimal pricePerPerson
    -boolean featured
    -int discountPercent}
    class PackageFlight{-String offerId
    -String flightNumber
    -int displayOrder}
    class PackageHotel{-Long hotelId
    -short nights
    -String photoUrls}
    class PackageActivity{-Long activityId
    -short dayNumber
    -String photoUrls}
    class PackageDay{-short dayNumber
    -String title
    -String body}
    class PackageDeparture{-LocalDate departureDate
    -int capacity}
    class StartingOption{-String key
    -LocalDate departureDate
    -int capacity
    -BigDecimal pricePerPerson
    -BigDecimal doublePriceTotal}
    class PackageCostSnapshot
    class AirportCountries{+countryOf(String) Optional~String~}
    PackageService --> TravelPackage
    PackageService --> PackageCapacityService
    PackageService --> AirportCountries
    TravelPackage "1" *-- "*" PackageFlight
    TravelPackage "1" *-- "*" PackageHotel
    TravelPackage "1" *-- "*" PackageActivity
    TravelPackage "1" *-- "*" PackageDay
    TravelPackage "1" *-- "*" PackageDeparture
    TravelPackage "1" *-- "*" StartingOption
    TravelPackage "1" *-- "0..1" PackageCostSnapshot
```
Package collections are stored in `package_flights`, `package_hotels`, `package_activities`, `package_days`, `package_departures` and `package_starting_options`. Starting options carry outbound and optional return flight snapshots, dated capacity and one- and two-adult prices. Admin-only `component_costs` stores flight and hotel quotes; estimates may be incomplete and are not the selling price. Remaining seats are calculated from seat-holding bookings for the option. `delete` deactivates a package. `AirportCountries` maps the origin airport to a starting country.

**CMP-05 Itinerary**
```mermaid
classDiagram
    class TripService{+createTrip(TripRequest, String) TripResponse
    +getTrip(Long, String) TripResponse
    +updateTrip(Long, TripRequest, String) TripResponse
    +deleteTrip(Long, String) void
    +addItem(...) ItineraryItemResponse
    +updateItem(...) ItineraryItemResponse
    +reorderItems(...) List~ItineraryItemResponse~
    +removeItem(Long, Short, Long, String) void}
    class Trip{-String name
    -LocalDate start
    -LocalDate end}
    class TripDay{-Short dayNumber}
    class ItineraryItem{-ItemType type
    -int position
    -String bookingDraft}
    TripService --> Trip
    Trip "1" *-- "*" TripDay
    TripDay "1" *-- "*" ItineraryItem
```

**CMP-06 Booking**
```mermaid
classDiagram
    class BookingService{+create(CreateBookingRequest) BookingResponse
    +cancel(Long) BookingResponse
    +listForCurrentUser() List~BookingResponse~
    +confirm(Long) void
    +expireOverdue() int
    +completeFinished() int}
    class BookingTransitioner{+apply(Long, BookingStatus) Booking
    +apply(Long, BookingStatus, String) Booking}
    class BookingAvailabilityChecker{+unavailableReason(Booking) Optional~String~}
    class BookingPriceResolver{+quote(CreateBookingRequest) Quote}
    class ShownPrices
    class BookingScheduler{~run() void}
    class Booking{-Long id
    -BookingStatus status
    -BigDecimal priceSnapshot
    -String statusReason
    -Instant expiresAt}
    BookingService --> BookingTransitioner
    BookingService --> BookingAvailabilityChecker
    BookingService --> BookingPriceResolver
    BookingPriceResolver ..> ShownPrices : "through price providers"
    BookingScheduler --> BookingService
    BookingService --> Booking
```
`BookingTransitioner` is the only class that changes `status`, and rejects transitions not allowed by FR-26. It records a reason (`PAYMENT_TIME_EXPIRED`, `FLIGHT_UNAVAILABLE`, `HOTEL_UNAVAILABLE`) when the checker finds the item no longer available. A booking keeps its row without a user link after the user is deleted. Flight and hotel price providers consult `ShownPrices`, an in-process 30-minute store of eligible configured-provider offers; provider-unavailable fallback results are excluded. A cache miss causes a current provider lookup, and the resulting amount can differ from the earlier display. Currency must match. The default unpaid deadline is one hour, shortened by an earlier future flight-offer expiry; both ordinary and package windows are configurable.

**CMP-07 Payment**
```mermaid
classDiagram
    class PaymentService{+start(Long) PaymentStartResponse
    +handleCallback(String) CallbackOutcome
    +getById(Long) PaymentResponse}
    class PaymentGateway{<<interface>>
    +initialize(CheckoutRequest) CheckoutSession
    +retrieve(String, String) CheckoutResult}
    class IyzicoPaymentGateway
    class MockPaymentGateway
    class Payment{-PaymentStatus status
    -String conversationId
    -BigDecimal amount}
    class AdminRefundRetry{<<interface>>
    +retry(long) void}
    class RefundService
    PaymentService --> PaymentGateway
    PaymentGateway <|.. IyzicoPaymentGateway
    PaymentGateway <|.. MockPaymentGateway
    PaymentService --> Payment
    PaymentService ..> BookingService
    AdminRefundRetry <|.. RefundService
```

**CMP-08 Admin**
```mermaid
classDiagram
    class AdminService{+activities(int) AdminPage
    +create(ActivityRequest) ActivityResponse
    +edit(long, ActivityRequest) ActivityResponse
    +deactivate(long) void
    +users(int, String) AdminPage
    +setActive(long, boolean, String) UserResponse
    +deleteUser(long, String) void
    +bookings(int) AdminPage
    +statistics() Statistics
    +reviews(int) Reviews
    +refunds(int, boolean) Refunds}
    class LandingSlideService{+listActive() List~LandingSlideResponse~
    +listAll() List~LandingSlideResponse~
    +create(LandingSlideRequest) LandingSlideResponse
    +update(Long, LandingSlideRequest) LandingSlideResponse
    +delete(Long) void}
    class UploadService{+store(MultipartFile) String}
    class LandingSlide{-String title
    -String imageUrl
    -int displayOrder
    -boolean active}
    class AdminReportRepository
    AdminService --> AdminReportRepository
    LandingSlideService --> LandingSlide
    AdminService ..> AdminRefundRetry
    AdminService ..> ReviewService
    LandingSlideService ..> UploadService
```
`deleteUser` refuses admin accounts and users with a `PENDING_PAYMENT` or `CONFIRMED` booking, removes trips, reviews, email records and reset tokens, and keeps finished bookings detached.

**CMP-09 Recommendation**
```mermaid
classDiagram
    class RecommendationService{+recommendHotels(int) List~Recommendation~
    +recommendPackages(int) List~Recommendation~}
    class Recommender{+recommendHotels(UserProfile, ...) List~Recommendation~
    -userVector() Map
    -itemVector() Map}
    class UserPreferenceService{+getMyPreferences() UserPreferenceResponse
    +replaceMyPreferences(UpdatePreferencesRequest) UserPreferenceResponse}
    class UserPreference{-Short budgetLevel
    -TravelStyle style
    -Set cities
    -Set amenities}
    RecommendationService --> Recommender
    RecommendationService --> UserPreferenceService
    UserPreferenceService --> UserPreference
```
`Recommender` is pure (no database access): cosine similarity between item vectors and the user vector built from preferences and booking history.

**CMP-10 Email**
```mermaid
classDiagram
    class EmailService{<<interface>>
    +sendRegistration(RegistrationEmailData) void
    +sendPasswordReset(PasswordResetEmailData, String) void
    +sendBookingConfirmation(BookingEmailData) void
    +sendPaymentReceipt(PaymentEmailData) void
    +sendCancellation(BookingEmailData, boolean) void
    +sendRefund(RefundEmailData) void}
    class AbstractEmailService{#deliver(EmailContent) void}
    class ResendEmailService
    class SmtpEmailService
    class EmailNotification{-EmailType type
    -EmailStatus status}
    EmailService <|.. AbstractEmailService
    AbstractEmailService <|-- ResendEmailService
    AbstractEmailService <|-- SmtpEmailService
    AbstractEmailService --> EmailNotification
```

**CMP-11 Reviews**
```mermaid
classDiagram
    class ReviewService{+create(CreateReviewRequest) ReviewResponse
    +update(Long, UpdateReviewRequest) ReviewResponse
    +delete(Long) ReviewResponse
    +list(Long, Long, int, int) ReviewPageResponse
    +eligibility(Long, Long) ReviewEligibilityResponse
    +ratingForHotel(Long) RatingResponse}
    class Review{-short rating
    -String comment
    -ReviewStatus status
    -Long bookingId
    -Long deletedBy}
    ReviewService --> Review
    ReviewService ..> BookingService
    Review "*" -- "1" User
    Review "0..1" -- "1" Booking
    Review "*" -- "0..1" Hotel
    Review "*" -- "0..1" TravelPackage
```

**CMP-12 Frontend**
```mermaid
classDiagram
    class Router{+routes}
    class AuthProvider{+login() void
    +logout() void
    +token String}
    class ProtectedRoute
    class RoleRoute
    class ApiClient{+request(path, options) Promise}
    class PageComponents
    class SharedComponents
    class MapComponents{+RouteMap
    +StopsMap}
    Router --> ProtectedRoute
    Router --> RoleRoute
    ProtectedRoute --> AuthProvider
    PageComponents --> ApiClient
    PageComponents --> SharedComponents
    PageComponents --> MapComponents
    ApiClient --> AuthProvider
```
`ApiClient` adds the JWT and maps the error format of the API conventions; `RoleRoute` hides admin pages from other roles.

### 3.2 Sequence or Collaboration Diagrams

#### 3.2.1 Use Case Design Coverage Matrix

| UC | Name | FR | Task / WBS | Components | Section |
|---|---|---|---|---|---|
| UC-01 | Register account | FR-01, 51 | T-01 / WBS-1.1 | CMP-01, 10 | 3.2.2 |
| UC-02 | Log in and log out | FR-02, 03, 06 | T-01 / WBS-1.1 | CMP-01, 12 | 3.2.3 |
| UC-03 | Reset password | FR-04, 51 | T-01 / WBS-1.2 | CMP-01, 10 | 3.2.4 |
| UC-04 | Manage profile | FR-05 | T-01 / WBS-1.2 | CMP-01 | 3.2.5 |
| UC-05 | Search and compare flights | FR-07–11 | T-02 / WBS-2.2–2.4 | CMP-02 | 3.2.6 |
| UC-06 | Search and compare hotels | FR-11–15 | T-03 / WBS-3.1–3.2 | CMP-03 | 3.2.7 |
| UC-07 | Browse packages | FR-16, 17 | T-04 / WBS-4.1–4.2 | CMP-04 | 3.2.8 |
| UC-08 | Manage packages and offerings | FR-18, 39 | T-04, T-08 | CMP-04, 08 | 3.2.9 |
| UC-09 | Plan itinerary | FR-19–23 | T-05 / WBS-5.1–5.2 | CMP-05 | 3.2.10 |
| UC-10 | Create booking | FR-24, 25 | T-06 / WBS-6.1 | CMP-06, 03 | 3.2.11 |
| UC-11 | Pay for booking | FR-30–33 | T-07 / WBS-7.2 | CMP-07, 06, 10 | 3.2.12 |
| UC-12 | View booking history | FR-28 | T-06 / WBS-6.2 | CMP-06 | 3.2.13 |
| UC-13 | Cancel booking and refund | FR-29, 34 | T-06, T-07 | CMP-06, 07, 10 | 3.2.14 |
| UC-14 | Retry failed refund | FR-35 | T-07, T-08 | CMP-08, 07 | 3.2.15 |
| UC-15 | Monitor users, bookings, statistics | FR-36–38, 41 | T-08 / WBS-8.1–8.2 | CMP-08 | 3.2.16 |
| UC-16 | Moderate reviews | FR-40 | T-08, T-12 | CMP-08, 11 | 3.2.17 |
| UC-17 | Get recommendations | FR-42–45 | T-09 / WBS-9.1 | CMP-09 | 3.2.18 |
| UC-18 | Write review and rating | FR-55–57 | T-12 / WBS-12.1–12.2 | CMP-11, 06 | 3.2.19 |
| UC-19 | Send email notification | FR-51–54 | T-11 / WBS-11.1 | CMP-10 | 3.2.20 |
| UC-20 | Update booking statuses | FR-27 | T-06 | CMP-06 | 3.2.21 |
| UC-21 | Run and deploy platform | FR-46–50 | T-10 / WBS-10.1–10.4 | platform | 3.2.22 |
| UC-22 | Navigate application | FR-58 | T-13 / WBS-13.6 | CMP-12 | 3.2.23 |
| UC-23 | Verify release end to end | FR-61, 62 | T-14, T-15 / WBS-15.1 | all | 3.2.24 |

Every use case below has the same layout: a line with actor, pre- and post-condition, the sequence diagram, then the main flow and the exception flows. Actors: UT-01 Guest, UT-02 Traveler, UT-03 Admin, UT-04 Travel API, UT-05 Payment gateway, UT-06 Email provider, UT-07 Scheduler, UT-08 Team member. "Ctl" is the controller of the component.

#### 3.2.2 UC-01 — Register account
**Actor:** UT-01, UT-06. **Pre:** not logged in. **Post:** `USER` account exists; registration email is requested.
```mermaid
sequenceDiagram
    actor G as Guest
    participant UI as Frontend
    participant Ctl as AuthController
    participant S as AuthService
    participant DB as UserRepository
    participant E as EmailService
    G->>UI: submit form
    UI->>Ctl: POST /auth/register
    Ctl->>S: register(request)
    alt invalid or email used
        S-->>Ctl: validation error / email already exists
        Ctl-->>UI: 400
    else valid
        S->>DB: save(User with hash)
        S->>E: sendRegistration(data)
        S-->>UI: 201 AuthResponse (JWT)
    end
```
**Main flow:** the form is validated, the password hashed, the user saved, the email requested, a JWT returned. **Exceptions:** invalid input gives field errors; a used email also gives 400 with a message; an email failure leaves the account and marks the notification `FAILED`.

#### 3.2.3 UC-02 — Log in and log out
**Actor:** UT-01/02. **Pre:** account exists. **Post:** session token held (login) or removed (logout).
```mermaid
sequenceDiagram
    actor U as User
    participant UI as Frontend
    participant S as AuthService
    participant DB as UserRepository
    U->>UI: email, password
    UI->>S: POST /auth/login
    S->>DB: findByEmail
    alt credentials match and active
        S-->>UI: JWT + user
        UI-->>U: open protected pages
    else wrong or inactive
        S-->>UI: 401 (wrong password) / 400 (deactivated)
        UI-->>U: error message
    end
    U->>UI: log out
    UI->>UI: delete token, go to login
```
**Main flow:** the password hash is checked and a signed JWT returned; logout is client-side because the JWT is stateless (the token expires). **Exceptions:** a wrong email or password gives 401; a deactivated account gets 400 with a message to contact support.

#### 3.2.4 UC-03 — Reset password
**Actor:** UT-01, UT-06. **Pre:** account exists. **Post:** new password active, token used.
```mermaid
sequenceDiagram
    actor U as User
    participant UI as Frontend
    participant S as AuthService
    participant T as PasswordResetTokenRepository
    participant E as EmailService
    U->>UI: enter email
    UI->>S: POST /auth/forgot-password
    S->>T: save(hash of token, expiry)
    S->>E: sendPasswordReset(data, rawToken)
    S-->>UI: 200 (same message always)
    U->>UI: open link, new password
    UI->>S: POST /auth/reset-password
    alt token valid
        S->>T: mark used, save new hash
        S-->>UI: 200
    else invalid or expired
        S-->>UI: error response
    end
```
**Main flow:** the raw token appears only in the email; only its hash is stored. **Exceptions:** an unknown or deactivated account gets the same 200 message and no email (no account disclosure); an invalid, used or expired token is rejected and the password stays unchanged.

#### 3.2.5 UC-04 — Manage profile
**Actor:** UT-02. **Pre:** logged in. **Post:** edited data stored.
```mermaid
sequenceDiagram
    actor U as Traveler
    participant UI as Frontend
    participant Ctl as UserController
    participant S as UserService
    U->>UI: edit profile
    UI->>Ctl: PUT /users/me
    Ctl->>S: updateCurrentUserProfile(req)
    alt valid
        S-->>UI: UserResponse
    else invalid
        S-->>UI: 400
    end
```
**Main flow:** the user is taken from the JWT, never from the request, so other profiles are unreachable. **Exceptions:** invalid fields give 400; no token gives 401.

#### 3.2.6 UC-05 — Search and compare flights
**Actor:** UT-01/02, UT-04. **Pre:** none. **Post:** offers shown; nothing stored.
```mermaid
sequenceDiagram
    actor U as User
    participant UI as Frontend
    participant S as FlightService
    participant P as FlightProvider
    U->>UI: origin, destination, date
    UI->>S: GET /flights/search
    S->>P: search(criteria)
    alt provider answers
        P-->>S: offers
        S-->>UI: filtered, sorted offers
    else unavailable or rate-limited
        S->>P: Mock search
        S-->>UI: fallback offers + message
    end
    U->>UI: open one offer
    UI->>S: GET /flights/offers/{id}
```
**Main flow:** the service filters (airline, price, time), sorts and returns offers; the UI lists them side by side. **Exceptions:** provider failure returns fallback data with a message (FR-11); invalid criteria give 400.

#### 3.2.7 UC-06 — Search and compare hotels
**Actor:** UT-01/02, UT-04. **Pre:** none. **Post:** hotels shown.
```mermaid
sequenceDiagram
    actor U as User
    participant UI as Frontend
    participant S as HotelService
    participant P as HotelProvider
    U->>UI: city, dates, filters
    UI->>S: GET /hotels/search
    S->>P: searchByCity(query)
    alt provider answers
        P-->>S: offers
        S-->>UI: filtered, sorted hotels
    else failure
        S-->>UI: fallback + message
    end
    U->>UI: open hotel
    UI->>S: GET /hotels/offers/{source}/{externalId}
    S->>P: findRoomOffers
    S-->>UI: rooms and prices
```
**Main flow:** results are filtered by price, rating and amenity (provider amenity codes mapped to `Amenity`) and sorted; detail adds room options. **Exceptions:** as UC-05.

#### 3.2.8 UC-07 — Browse travel packages
**Actor:** UT-01/02. **Pre:** none. **Post:** none.
```mermaid
sequenceDiagram
    actor U as User
    participant UI as Frontend
    participant S as PackageService
    participant DB as TravelPackageRepository
    U->>UI: destination or keyword
    UI->>S: GET /packages
    S->>DB: search
    DB-->>S: packages
    S-->>UI: list with ratings
    U->>UI: open package
    UI->>S: GET /packages/{id}
    alt found
        S-->>UI: parts, starting options, prices, rating
        U->>UI: choose starting option and party
    else missing or inactive
        S-->>UI: 404
    end
```
**Main flow:** active packages with available future dates are listed. Detail shows flights, hotels, activities and ratings; the traveler selects a starting option and party for pricing and booking. Before selection, the displayed price is a starting price. **Exceptions:** unknown id gives 404; no match gives an empty state.

#### 3.2.9 UC-08 — Manage packages and offerings
**Actor:** UT-03. **Pre:** logged in as `ADMIN`. **Post:** package, activity or landing slide changed.
```mermaid
sequenceDiagram
    actor A as Admin
    participant UI as Frontend
    participant Sec as SecurityConfig
    participant S as PackageService / AdminService / LandingSlideService
    participant U as UploadService
    A->>UI: edit package, activity or slide
    UI->>Sec: POST/PUT/DELETE with JWT
    alt role ADMIN
        UI->>U: POST /admin/uploads (image)
        U-->>UI: image URL
        Sec->>S: create / update / delete
        S-->>UI: response
    else other role
        Sec-->>UI: 403
    end
```
**Main flow:** the role check happens before the service; images are uploaded first and referenced by URL. Packages include starting and return flight options, dated capacity, occupancy prices, ordered items, day content, discount and featured flag. Admin-only cost snapshots can contain flight and hotel estimates; they are not the selling price and can be incomplete. Activities and landing slides have separate admin services. Deleting a package only deactivates it. **Exceptions:** non-admin gets 403; invalid data gets 400.

#### 3.2.10 UC-09 — Plan itinerary
**Actor:** UT-02. **Pre:** logged in. **Post:** trip, days and items stored for the owner.
```mermaid
sequenceDiagram
    actor U as Traveler
    participant UI as Frontend
    participant S as TripService
    participant DB as TripRepository
    U->>UI: create trip, add items
    UI->>S: POST /trips, POST /trips/{id}/days/{n}/items
    S->>DB: save(trip, days, items)
    alt owner matches
        S-->>UI: TripResponse
    else other user's trip
        S-->>UI: 404 not found
    end
    U->>UI: print view
    UI->>S: GET /trips/{id}
```
**Main flow:** days are generated within the date range; items (flight, hotel, activity, text) are added, edited, reordered (`PATCH …/items/order`) or removed; a bookable item can carry a booking draft that later becomes a separate booking (UC-10). A package the traveler builds is saved only in the browser, not across devices. The print page renders the same response without navigation. **Exceptions:** trip dates cannot change while items exist (400); a reorder must list every item of the day once (400); another user's trip is not found (404).

#### 3.2.11 UC-10 — Create booking
**Actor:** UT-02. **Pre:** logged in, item chosen. **Post:** booking `PENDING_PAYMENT` with price snapshot.
```mermaid
sequenceDiagram
    actor U as Traveler
    participant UI as Frontend
    participant S as BookingService
    participant PR as BookingPriceResolver
    participant SP as ShownPrices
    participant H as HotelService
    participant CP as PackageCapacityService
    U->>UI: book item (choose starting option for package)
    UI->>S: POST /bookings
    S->>PR: quote(request)
    opt flight or hotel
        PR->>SP: find matching shown price
        alt no matching shown price
            PR->>PR: retrieve current provider offer
        end
    end
    alt price ok
        S->>H: ensureStored(offer) (hotel only)
        S->>CP: saveIfSeatsLeft(booking) (package only)
        CP-->>S: PENDING_PAYMENT, snapshot, expiresAt saved
        S-->>UI: BookingResponse (summary)
    else invalid item
        S-->>UI: 400
    else sold-out starting option
        S-->>UI: 409
    end
```
**Main flow:** exactly one item per booking; an itinerary can produce separate bookings, and a flight and stay may share one checkout. The server stores its resolved price at creation: matching recently shown flight or hotel offers can be reused, otherwise a current provider price can differ. The default deadline is one hour, or earlier when a flight has an earlier future offer expiry. A package booking selects a dated starting option and its capacity; one or two adults and up to 15 children are supported. **Exceptions:** a different currency, unavailable offer, insufficient capacity or missing payment profile is reported.

#### 3.2.12 UC-11 — Pay for booking
**Actor:** UT-02, UT-05, UT-06. **Pre:** booking `PENDING_PAYMENT`. **Post:** payment `SUCCEEDED` and booking `CONFIRMED`, or `FAILED`; calling services send confirmation and receipt emails.
```mermaid
sequenceDiagram
    actor U as Traveler
    participant UI as Frontend
    participant P as PaymentService
    participant G as PaymentGateway
    participant B as BookingService
    participant E as EmailService
    U->>UI: pay
    UI->>P: POST /bookings/{id}/payments or /payments (multiple bookings)
    P->>G: initialize(request)
    G-->>UI: checkout URL (payment PENDING)
    U->>G: card data on hosted page
    alt browser returns with token
        G->>P: POST /payments/iyzico/callback
    else gateway webhook
        G->>P: POST /payments/iyzico/webhook
        P->>P: authenticate webhook
    end
    P->>G: retrieve(token)
    alt success
        P->>B: confirm(bookingId)
        P->>E: sendBookingConfirmation, sendPaymentReceipt
    else failure
        P-->>UI: payment FAILED, booking stays PENDING_PAYMENT
    end
```
**Main flow:** a browser callback or an authenticated gateway webhook triggers retrieval of the payment result using the token. The frontend redirect itself does not establish payment success, and repeated notifications are handled idempotently. **Exceptions:** a failed payment allows a new attempt with a new record; a second payment for a confirmed booking is logged as a refund case.

#### 3.2.13 UC-12 — View booking history
**Actor:** UT-02. **Pre:** logged in. **Post:** none.
```mermaid
sequenceDiagram
    actor U as Traveler
    participant UI as Frontend
    participant S as BookingService
    participant DB as BookingRepository
    U->>UI: open My Bookings
    UI->>S: GET /bookings
    S->>DB: findByUser(current user)
    DB-->>S: bookings
    S-->>UI: list with statuses
```
**Main flow:** only the caller's bookings are returned; past bookings carry a "write a review" link (UC-18). **Exceptions:** no token gives 401; an empty list shows an empty state.

#### 3.2.14 UC-13 — Cancel booking and refund
**Actor:** UT-02, UT-05, UT-06. **Pre:** eligible `PENDING_PAYMENT` or `CONFIRMED` booking. **Post:** booking `CANCELLED`; an eligible refund is requested if due.
```mermaid
sequenceDiagram
    actor U as Traveler
    participant UI as Frontend
    participant B as BookingCancellationService
    participant T as BookingTransitioner
    participant P as RefundService
    participant E as EmailService
    U->>UI: cancel
    UI->>B: POST /bookings/{id}/cancel
    alt status is PENDING_PAYMENT
        B->>T: apply(id, CANCELLED)
        B->>E: sendCancellation(data, false)
        B-->>UI: BookingResponse
    else CONFIRMED and cancellable
        B->>T: apply(id, CANCELLED)
        opt refund amount is positive
            B->>P: claim payment for refund
        end
        B->>E: sendCancellation(data, refund due)
        opt refund amount is positive
            B->>P: execute(paymentId)
        end
        B-->>UI: BookingResponse
    else final state or other user
        B-->>UI: 409 / 404
    end
```
**Main flow:** the traveler previews the cancellation. A confirmed booking is cancelled only if the applicable hotel, flight or date policy permits it; any refund can be reduced by a flight penalty or be zero. A positive refund is claimed and executed; the gateway result is recorded. Cancellation and refund emails are attempted. Administrators can cancel eligible bookings with a full refund of the paid amount. Final states and another user's booking are refused.

#### 3.2.15 UC-14 — Retry failed refund
**Actor:** UT-03, UT-05. **Pre:** payment `REFUND_FAILED`. **Post:** refund retried through the payment gateway.
```mermaid
sequenceDiagram
    actor A as Admin
    participant UI as Frontend
    participant C as AdminController
    participant P as RefundService
    participant G as PaymentGateway
    A->>UI: retry
    UI->>C: POST /admin/refunds/{id}/retry
    C->>P: retry(paymentId)
    alt claimed
        P->>G: refund request
        G-->>P: refund result
        P->>P: record REFUNDED or REFUND_FAILED
        P-->>C: return
        C-->>UI: 202 Accepted
    else not failed or already claimed
        P-->>C: state conflict
        C-->>UI: 409
    end
```
**Main flow:** the failed attempt is claimed before a new gateway request. The direct gateway result is recorded before the controller returns 202; 202 does not guarantee a successful refund. **Exceptions:** non-admin access and inappropriate states are refused.

#### 3.2.16 UC-15 — Monitor users, bookings and statistics
**Actor:** UT-03. **Pre:** `ADMIN`. **Post:** user or booking state may change.
```mermaid
sequenceDiagram
    actor A as Admin
    participant UI as Frontend
    participant S as AdminService
    participant R as AdminReportRepository
    A->>UI: open dashboard
    UI->>S: GET /admin/statistics, /users?search, /bookings
    S->>R: aggregate queries
    R-->>S: counts, sums
    S-->>UI: pages and chart data
    A->>UI: deactivate, reactivate or delete user
    UI->>S: PATCH or DELETE /admin/users/{id}
    alt eligible
        S-->>UI: updated user / 204
    else admin or open booking
        S-->>UI: 400
    end
    A->>UI: cancel or complete eligible booking
    UI->>S: update booking status
    S-->>UI: result
```
**Main flow:** users and bookings can be searched; admins can cancel or complete eligible bookings. Statistics are drawn as charts. **Alternative flow (FR-37):** the admin deactivates, reactivates or deletes an eligible user; finished bookings stay without the user link. **Exceptions:** non-admin 403; deleting an admin, oneself or a user with an open booking is refused.

#### 3.2.17 UC-16 — Moderate reviews
**Actor:** UT-03. **Pre:** review `PUBLISHED`. **Post:** review `DELETED`.
```mermaid
sequenceDiagram
    actor A as Admin
    participant UI as Frontend
    participant S as ReviewService
    A->>UI: delete review
    UI->>S: DELETE /reviews/{id}
    alt exists
        S-->>UI: status DELETED, rating recalculated
    else missing
        S-->>UI: 404
    end
```
**Main flow:** status changes only; deleted reviews are hidden and excluded from the average. **Exceptions:** 403 for non-admins, 404 for an unknown review.

#### 3.2.18 UC-17 — Get recommendations
**Actor:** UT-02. **Pre:** logged in. **Post:** ranked list shown.
```mermaid
sequenceDiagram
    actor U as Traveler
    participant UI as Frontend
    participant S as RecommendationService
    participant R as Recommender
    U->>UI: open hotel or package page
    UI->>S: GET /recommendations/hotels
    S->>S: load preferences and history
    S->>R: recommendHotels(profile, candidates, popularity)
    alt user has data
        R-->>S: ranked by cosine similarity
    else no data
        R-->>S: popular / top-rated
    end
    S-->>UI: cards
```
**Main flow:** the user vector comes from stored preferences and past bookings. **Exceptions:** a new user receives the popular list (FR-44).

#### 3.2.19 UC-18 — Write review and rating
**Actor:** UT-02. **Pre:** `COMPLETED` booking for the hotel or package. **Post:** review `PUBLISHED`.
```mermaid
sequenceDiagram
    actor U as Traveler
    participant UI as Frontend
    participant S as ReviewService
    participant B as BookingRepository
    UI->>S: GET /reviews/eligibility
    U->>UI: rating 1-5, text
    UI->>S: POST /reviews
    S->>B: completed booking exists?
    alt eligible and first review
        S-->>UI: ReviewResponse
    else not eligible or duplicate
        S-->>UI: 409 review rule violated
    end
```
**Main flow:** the review is tied to the user's completed booking, and the hotel or package target is derived from it; one review per booking and per user and target; the author may edit it (`PUT /reviews/{id}`), an admin deletes it (UC-16). **Exceptions (409):** booking not completed, already reviewed, or review already deleted. 

#### 3.2.20 UC-19 — Send email notification
**Actor:** UT-06. **Pre:** triggering event. **Post:** `email_notification` is `SENT` or `FAILED`. Registration, reset, booking, payment, cancellation and refund paths call the email service.
```mermaid
sequenceDiagram
    participant C as Calling service
    participant E as EmailService
    participant T as EmailTemplates
    participant X as Email provider
    participant DB as EmailNotificationRepository
    C->>E: sendX(data)
    E->>T: render(type, data)
    E->>X: deliver
    alt accepted
        E->>DB: save(SENT)
    else error
        E->>DB: save(FAILED)
    end
```
**Main flow:** six email types are sent by the calling services of UC-01, 03, 11, 13; delivery is synchronous and the outcome is stored in a new transaction (the database also allows `QUEUED`, which this path does not use). **Exceptions:** delivery errors never roll back the business action.

#### 3.2.21 UC-20 — Update booking statuses
**Actor:** UT-07. **Pre:** time passes. **Post:** overdue bookings `EXPIRED`, finished ones `COMPLETED`.
```mermaid
sequenceDiagram
    participant Sch as BookingScheduler
    participant S as BookingService
    participant T as BookingTransitioner
    Sch->>S: expireOverdue()
    S->>T: apply(id, EXPIRED)
    Sch->>S: completeFinished()
    S->>T: apply(id, COMPLETED)
```
**Main flow:** runs every 60 seconds; `PackageDepartureScheduler` deactivates departed packages the same way. **Exceptions:** a booking paid meanwhile is no longer `PENDING_PAYMENT` and is skipped.

#### 3.2.22 UC-21 — Run and deploy platform
**Actor:** UT-08. **Pre:** repository access. **Post:** services running.
```mermaid
sequenceDiagram
    actor M as Team member
    participant GH as GitHub Actions
    participant R as Render / hosting
    M->>GH: push, pull request
    GH->>GH: backend-ci, frontend-ci tests
    alt green and merged to main
        GH->>R: deploy backend / frontend separately
        R-->>M: GET /api/v1/health OK
    else red
        GH-->>M: failed check
    end
```
**Main flow:** locally `docker compose up` starts backend, PostgreSQL and Mailpit; deployment is per service from `main`. **Exceptions:** failing tests block the merge; a backend deployment never recreates the database.

#### 3.2.23 UC-22 — Navigate application
**Actor:** UT-01/02/03. **Pre:** app loaded. **Post:** page shown or redirected.
```mermaid
sequenceDiagram
    actor U as User
    participant R as Router
    participant G as ProtectedRoute / RoleRoute
    U->>R: open URL
    R->>G: check token and role
    alt allowed
        G-->>U: page in shell
    else no token
        G-->>U: redirect to login
    else wrong role
        G-->>U: forbidden page
    end
```
**Main flow:** every page uses the shared shell (navbar, footer, theme) and works on phone-size screens. **Exceptions:** unknown URL shows the not-found page.

#### 3.2.24 UC-23 — Verify release end to end
**Actor:** UT-08. **Pre:** deployed system. **Post:** result recorded in the test report.
```mermaid
sequenceDiagram
    actor M as Team member
    participant FE as Deployed frontend
    participant BE as Deployed backend
    M->>FE: run demo scenario (register, search, book, pay, review)
    FE->>BE: REST calls
    BE-->>FE: results
    FE-->>M: each step passes or fails
```
**Main flow:** the integration run walks the traveler and admin flows above. **Exceptions:** a failing step becomes a defect and the run repeats after the fix.

### 3.3 Data Flow Diagram

The DFDs of Requirements Specification 5.3 (`docs/images/dfd0–dfd2`) are kept in structure and updated below. Data stores: D1 Users, D2 Catalog, D3 Trips, D4 Bookings, D5 Payments, D6 Reviews, D7 Preferences, D8 Email notifications.

#### 3.3.1 Level 0 — Context Diagram

```mermaid
flowchart LR
    T["Traveler / Guest"]
    A["Administrator"]
    TA["Travel APIs"]
    PG["Payment gateway"]
    EM["Email provider"]
    S(("0 Travel Platform"))
    T -->|"credentials, search, booking, trip, review, preferences"| S
    S -->|"token, offers, packages, summary, receipt, recommendations"| T
    A -->|"offering data, moderation, refund retry"| S
    S -->|"lists, statistics"| A
    S -->|"offer requests"| TA
    TA -->|"offers"| S
    S -->|"checkout request, refund request"| PG
    PG -->|"payment and refund result"| S
    S -->|"emails"| EM
```
**Diagram notes:** one process, five external entities. The traveler and guest supply account, search, booking and review data; the administrator supplies content and moderation actions; the three external systems exchange offers, payment results and emails. No change from the specification except the wording of the gateway flow.

#### 3.3.2 Level 1 — Main System Processes

```mermaid
flowchart TB
    T["Traveler / Guest"]
    A["Administrator"]
    TA["Travel APIs"]
    PG["Payment gateway"]
    EM["Email provider"]
    P1(("1.0 Manage accounts"))
    P2(("2.0 Search flights and hotels"))
    P3(("3.0 Manage packages and content"))
    P4(("4.0 Plan itineraries"))
    P5(("5.0 Manage bookings"))
    P6(("6.0 Process payments"))
    P7(("7.0 Manage reviews"))
    P8(("8.0 Recommend"))
    P9(("9.0 Administer"))
    P10(("10.0 Send emails"))
    D1[("D1 Users")]
    D2[("D2 Catalog")]
    D3[("D3 Trips")]
    D4[("D4 Bookings")]
    D5[("D5 Payments")]
    D6[("D6 Reviews")]
    D7[("D7 Preferences")]
    D8[("D8 Email")]
    T -->|account data| P1
    P1 <--> D1
    T -->|search| P2
    P2 <-->|offer requests, offers| TA
    P2 <--> D2
    T -->|package query| P3
    A -->|offering data, slides, images| P3
    P3 <--> D2
    T -->|trip data| P4
    P4 <--> D3
    T -->|booking, cancel| P5
    P5 <--> D4
    P5 -->|eligible refund request| P6
    T -->|payment start| P6
    P6 <-->|checkout, refund, result| PG
    P6 <--> D5
    P6 -->|booking status| D4
    T -->|review| P7
    P7 <--> D6
    T -->|preferences| P8
    P8 <--> D7
    D4 --> P8
    D2 --> P8
    A -->|actions| P9
    P9 <--> D1
    P9 --> D4
    P9 --> D5
    P9 --> D6
    P9 -->|delete user data| D3
    P1 & P5 & P6 -->|email request| P10
    P10 -->|emails| EM
    P10 --> D8
```

| Process | Name | Input flows | Output flows | Data store(s) | FR / UC |
|---|---|---|---|---|---|
| 1.0 | Manage accounts | account data, credentials | token, profile, email request | D1 | FR-01–06 / UC-01–04 |
| 2.0 | Search flights and hotels | search criteria, offers | offer list, detail, fallback | D2 | FR-07–15 / UC-05, 06 |
| 3.0 | Manage packages and content | package query, offering data, slides, images | packages, details, landing slides | D2 | FR-16–18, 39 / UC-07, 08 |
| 4.0 | Plan itineraries | trip data | day-by-day plan | D3 | FR-19–23 / UC-09 |
| 5.0 | Manage bookings | booking request, cancel, time | summary, status, refund request | D4 | FR-24–29 / UC-10, 12, 13, 20 |
| 6.0 | Process payments | payment start, gateway result, refund retry | checkout redirect, receipt, booking status | D4, D5 | FR-30–35 / UC-11, 13, 14 |
| 7.0 | Manage reviews | review data, deletion | review, rating | D6, D4 | FR-40, 55–57 / UC-16, 18 |
| 8.0 | Recommend | preferences, history | ranked lists | D7, D4, D2, D6 | FR-42–45 / UC-17 |
| 9.0 | Administer platform | admin actions, user search | lists, statistics, user changes | D1, D4, D5, D6, D3, D8 | FR-36–41 / UC-15 |
| 10.0 | Send emails | email requests | emails, record | D8 | FR-51–54 / UC-19 |

**Diagram notes:** Each process maps to one or two components (1.0 CMP-01; 2.0 CMP-02/03; 3.0 CMP-04; 4.0 CMP-05; 5.0 CMP-06; 6.0 CMP-07; 7.0 CMP-11; 8.0 CMP-09; 9.0 CMP-08; 10.0 CMP-10). The external flows equal those of Level 0: traveler and administrator inputs, travel API requests and offers, gateway requests and results, emails. Process 6.0 writes booking status into D4 only after the gateway result is confirmed.

#### 3.3.3 Level 2 — Process 6.0 Process payments and refunds

| Field | Description |
|---|---|
| **Parent process** | 6.0 — Process payments |
| **Related Project Plan subtask** | WBS-7.2 |
| **Related use case(s)** | UC-11, UC-13, UC-14 |
| **Related functional requirement(s)** | FR-30–35 |
| **Reason for decomposition** | It changes two stores, talks to an external system and must stay consistent when the gateway repeats a message (NFR-09). |

```mermaid
flowchart LR
    T["Traveler"]
    A["Administrator"]
    PG["Payment gateway"]
    P5(("5.0 Manage bookings"))
    P10(("10.0 Send emails"))
    D4[("D4 Bookings")]
    D5[("D5 Payments")]
    S1(("6.1 Start checkout"))
    S2(("6.2 Process gateway result"))
    S3(("6.3 Request refund"))
    S4(("6.4 Retry failed refund"))
    S5(("6.5 Show receipt"))
    T -->|payment start| S1
    D4 -->|booking to pay| S1
    S1 -->|checkout request| PG
    S1 -->|payment PENDING| D5
    S1 -->|checkout redirect| T
    PG -->|callback or authenticated webhook token| S2
    S2 -->|payment status| D5
    S2 -->|booking status| D4
    S2 -->|email request| P10
    P5 -->|refund request| S3
    S3 -->|refund request| PG
    PG -->|direct refund result| S3
    S3 -->|refund status| D5
    S3 -->|refund email request| P10
    A -->|refund retry| S4
    D5 -->|REFUND_FAILED payment| S4
    S4 -->|refund request| S3
    D5 -->|succeeded payment| S5
    S5 -->|receipt| T
```

| Sub | Name | Input | Output | Purpose |
|---|---|---|---|---|
| 6.1 | Start checkout | payment start, booking to pay | checkout request, redirect, payment `PENDING` | open a hosted checkout |
| 6.2 | Process gateway result | token, result | payment status, booking status, email request | the only place where payments and bookings are confirmed or failed; ignores repeats |
| 6.3 | Request refund | refund request, direct gateway result | refund status, email request | request a refund and record the direct gateway result |
| 6.4 | Retry failed refund | admin retry, failed payment | refund request | send a failed refund again |
| 6.5 | Show receipt | succeeded payment | receipt | show booking, amount, date |

**Diagram notes:** The flows that cross the boundary (payment start, redirect, gateway exchange, booking and payment stores, refund request from 5.0, retry from 9.0, email request, receipt) are those of process 6.0 in Level 1. Detail beyond this level for other processes is given by the sequence diagrams of 3.2.

#### DFD Updates from Requirements Analysis

| Diagram / process affected | Change | Reason | Related |
|---|---|---|---|
| L1 / 6.0, L2 / 6.2 | Process a callback or authenticated webhook, then retrieve the payment result from the gateway | Both notification paths lead to the same settlement logic | FR-31, FR-32 / CMP-07 |
| L1 / 5.0 → 6.0 | Cancellation requests an eligible refund | `BookingCancellationService` coordinates with `RefundService` | FR-34 / UC-13 |
| L1 / 2.0, 3.0 | Fallback data flow from the mock provider added to 2.0 | the provider interface falls back to mock data | FR-11 / CMP-02, 03 |
| L1 / 3.0 | Landing slides and image uploads added; package data extended | Requirements Specification v1.2 and PRs #72–#77 | FR-16–18, 39 / CMP-04, 08 |
| L1 / 9.0 | User deletion removes trips, reviews, email records and tokens (D3, D6, D8, D1) and keeps finished bookings | FR-37 as changed in v1.2 | FR-37 / CMP-08 |
| L1 / 1.0, 5.0, 6.0 → 10.0 | Account, booking, payment and refund services call the email service | Calls exist for the six email types; delivery depends on configuration | FR-51–53 / UC-19 |
| L0 | none | external data exchanges are unchanged | — |
