# Shahrud — ER model v1.5

**24 December 2026 · WBS-13.2 · Implementation review draft**

This revision documents migrations through `V202612232200`. The [Flyway migrations](../../backend/src/main/resources/db/migration/) define the physical schema. [Glossary v1.4](../glossary_v1.4.md) defines domain terms. This revision is open for review against [FR-59 and SC-13](../requirements-spec-v1.3.md).

The prior v1.4 review applied the first 26 migrations to PostgreSQL. The ten later migrations add two tables and alter existing tables; this revision has not been validated against a clean PostgreSQL instance. The v1.5 SVGs are generated from the Mermaid definitions below; v1.4 figures remain historical.

## Changes since [v1.4](er-diagram_v1.4.md)

- Added dated package starting options with outbound and optional return flight snapshots, individual capacity and prices.
- Added two-adult prices and admin-only component-cost JSON, booking fare terms, starting option reference and traveler-list fields.
- Checkout tokens and gateway payment IDs can be shared by payment rows. Payments store the eligible refund amount.
- Uploaded pictures are stored in the database with an optional owner.

## Changes since [v1.3](er-diagram_v1.3.md)

- Accounts use `roles` and `user_roles`. Finished bookings can outlive their owners.
- Packages now include flight snapshots, ordered stops, day text, photo URLs, map locations, featured placement, discounts and a cover image. Departure dates and capacities remain per package.
- `landing_slides` stores home page content independently. Itinerary items can hold booking drafts.
- The diagrams distinguish enforced foreign keys from application references. The migrations create no `webhook_events` table.

## Reading the diagrams

Each line represents a PostgreSQL foreign key. A solid line means the child primary key includes the foreign key. Other foreign keys use dashed lines. The circle at an end means zero is allowed, a bar means one and a fork means many. The diagrams show what the database permits.

In each table, `PK` marks a primary key or part of a composite primary key, `FK` a foreign key and `UK` a single-column unique constraint. Only columns marked **nullable** can contain SQL nulls. Numeric precision and scale appear in the comment column. `float8` means double precision. `timestamp` and `time` have no time zone. `timestamptz` includes time zone handling.

The linked SVGs are scalable; zoom in to read the detailed columns. Connectors join tables. Read the child column marked `FK` and the parent primary key to identify the reference. The column comment `nullable` marks nullable columns. Figures 3A and 3B split the catalog and package details for readability.

## 1. Relationship overview

[Open Figure 1 as SVG](figures/v1.5/er-overview.svg)

The overview shows the full foreign key graph. The five detail views below give each table one complete definition. A parent from another view appears by name only.

```mermaid
erDiagram
    direction LR
    users ||--o{ user_roles : "has"
    roles ||--o{ user_roles : "grants"
    users ||..o{ password_reset_tokens : "requests"
    users ||--o| user_preferences : "has"
    user_preferences ||--o{ preferred_cities : "lists"
    user_preferences ||--o{ preferred_amenities : "lists"
    amenities ||--o{ preferred_amenities : "chosen in"
    hotels ||--o{ hotel_amenities : "offers"
    amenities ||--o{ hotel_amenities : "available in"
    packages ||--o{ package_departures : "offers"
    packages ||--o{ package_starting_options : "offers"
    packages ||--o{ package_flights : "includes"
    packages ||--o{ package_hotels : "includes"
    hotels ||--o{ package_hotels : "appears in"
    packages ||--o{ package_activities : "includes"
    activities ||--o{ package_activities : "appears in"
    packages ||..o{ package_days : "described by"
    users |o..o{ bookings : "places"
    bookings ||..o{ payments : "has attempts"
    bookings ||..o| reviews : "supports"
    hotels |o..o{ reviews : "reviewed in"
    users ||..o{ reviews : "writes"
    users |o..o{ reviews : "moderates"
    users ||..o{ trips : "owns"
    trips ||..o{ trip_days : "contains"
    trip_days ||..o{ itinerary_items : "contains"
    bookings |o..o{ itinerary_items : "linked to"
    hotels |o..o{ itinerary_items : "linked to"
    activities |o..o{ itinerary_items : "linked to"
    users ||..o{ email_notifications : "receives"
    users |o..o{ uploaded_pictures : "uploads"
    bookings |o..o{ email_notifications : "concerns"
    landing_slides
```

## 2. Accounts, preferences and notifications

[Open Figure 2 as SVG](figures/v1.5/er-accounts.svg)

A user can hold multiple roles and have one preference record. Each delivery attempt belongs to a user and may also refer to a booking.

```mermaid
erDiagram
    users ||--o{ user_roles : "has"
    roles ||--o{ user_roles : "grants"
    users ||..o{ password_reset_tokens : "requests"
    users ||--o| user_preferences : "has"
    user_preferences ||--o{ preferred_cities : "lists"
    user_preferences ||--o{ preferred_amenities : "lists"
    amenities ||--o{ preferred_amenities : "chosen in"
    users ||..o{ email_notifications : "receives"
    bookings |o..o{ email_notifications : "concerns"

    users {
        bigint id PK
        varchar(120) email UK
        varchar(255) password_hash
        varchar(60) first_name
        varchar(60) last_name
        varchar(30) phone_number "nullable"
        boolean is_active
        timestamp created_at
        timestamp updated_at
        varchar(32) identity_number "nullable"
        varchar(255) address "nullable"
        varchar(100) city "nullable"
        varchar(100) country "nullable"
    }

    roles {
        bigint id PK
        varchar(50) name UK
    }

    user_roles {
        bigint user_id PK,FK
        bigint role_id PK,FK
    }

    password_reset_tokens {
        bigint id PK
        bigint user_id FK
        varchar(64) token_hash UK
        timestamptz expires_at
        timestamptz used_at "nullable"
        timestamptz created_at
    }

    user_preferences {
        bigint user_id PK,FK
        smallint budget_level "nullable"
        varchar(20) travel_style "nullable"
        timestamptz created_at
        timestamptz updated_at
    }

    preferred_cities {
        bigint user_id PK,FK
        varchar(100) city PK
        timestamptz created_at
    }

    preferred_amenities {
        bigint user_id PK,FK
        bigint amenity_id PK,FK
        timestamptz created_at
    }

    email_notifications {
        bigint id PK
        bigint user_id FK
        bigint booking_id FK "nullable"
        varchar(30) type
        varchar(255) recipient
        varchar(10) status
        timestamptz sent_at "nullable"
        text error_message "nullable"
        timestamptz created_at
    }
```

## 3A. Hotels, activities and landing slides

[Open Figure 3A as SVG](figures/v1.5/er-catalog.svg)

Hotels and user preferences share the amenity catalog. An activity can appear in packages or in a personal itinerary. Landing slides have their own display order and no foreign keys.

```mermaid
erDiagram
    hotels ||--o{ hotel_amenities : "offers"
    amenities ||--o{ hotel_amenities : "available in"

    hotels {
        bigint id PK
        varchar(30) source
        varchar(100) external_id
        varchar(200) name
        varchar(100) city
        varchar(100) country
        varchar(300) address "nullable"
        smallint stars "nullable"
        smallint price_level "nullable"
        varchar(500) main_photo_url "nullable"
        varchar(500) thumbnail_url "nullable"
        timestamp created_at
        timestamp updated_at
    }

    hotel_amenities {
        bigint hotel_id PK,FK
        bigint amenity_id PK,FK
    }

    amenities {
        bigint id PK
        varchar(40) code UK
        varchar(100) name
        timestamp created_at
        timestamp updated_at
    }

    activities {
        bigint id PK
        varchar name
        varchar city
        text description "nullable"
        integer duration_minutes
        numeric price "numeric(10,2)"
        char(3) currency
        boolean active
        timestamptz created_at
        timestamptz updated_at
    }

    landing_slides {
        bigint id PK
        varchar(60) badge "nullable"
        varchar(160) title
        varchar(600) body "nullable"
        varchar(500) image_url
        varchar(200) image_alt "nullable"
        varchar(60) cta_label "nullable"
        varchar(300) cta_link "nullable"
        integer display_order
        boolean active
        timestamptz created_at
        timestamptz updated_at
    }
```

## 3B. Packages and departures

[Open Figure 3B as SVG](figures/v1.5/er-packages.svg)

The package owns the departure schedule and the ordered flight, hotel and activity entries. Day text belongs to the package. A day number alone does not link an entry to a day row.

```mermaid
erDiagram
    packages ||--o{ package_departures : "offers"
    packages ||--o{ package_starting_options : "offers"
    packages ||--o{ package_flights : "includes"
    packages ||--o{ package_hotels : "includes"
    hotels ||--o{ package_hotels : "appears in"
    packages ||--o{ package_activities : "includes"
    activities ||--o{ package_activities : "appears in"
    packages ||..o{ package_days : "described by"

    packages {
        bigint id PK
        varchar(160) title
        varchar(120) destination
        text description "nullable"
        smallint duration_days
        numeric price_per_person "numeric(10,2)"
        numeric double_price_total "numeric(12,2), nullable"
        jsonb component_costs "nullable"
        char(3) currency
        varchar(120) flight_origin "nullable"
        varchar(120) flight_destination "nullable"
        varchar(120) airline "nullable"
        boolean active
        timestamptz created_at
        timestamptz updated_at
        boolean featured
        smallint discount_percent "nullable"
        varchar(500) cover_image_url "nullable"
    }

    package_departures {
        bigint package_id PK,FK
        date departure_date PK
        integer capacity
    }

    package_starting_options {
        bigint package_id PK,FK
        varchar(36) option_key PK
        date departure_date
        integer capacity
        numeric price_per_person "numeric(10,2)"
        numeric double_price_total "numeric(12,2), nullable"
        varchar(30) offer_source
        varchar(255) offer_id
        varchar(3) origin
        varchar(3) destination
        varchar(120) airline "nullable"
        varchar(255) flight_number "nullable"
        varchar(40) departure_at
        varchar(40) arrival_at "nullable"
        integer duration_minutes "nullable"
        integer stops "nullable"
        varchar(30) return_source "nullable"
        varchar(255) return_offer_id "nullable"
        varchar(3) return_origin "nullable"
        varchar(3) return_destination "nullable"
        varchar(120) return_airline "nullable"
        varchar(255) return_flight_number "nullable"
        varchar(40) return_departure_at "nullable"
        varchar(40) return_arrival_at "nullable"
        integer return_duration_minutes "nullable"
        integer return_stops "nullable"
    }

    package_flights {
        bigint package_id PK,FK
        integer flight_order PK
        bigint flight_id "nullable"
        varchar(120) origin "nullable"
        varchar(120) destination "nullable"
        varchar(120) airline "nullable"
        timestamptz created_at
        timestamptz updated_at
        integer display_order
        varchar(30) offer_source "nullable"
        varchar(255) offer_id "nullable"
        varchar(255) flight_number "nullable"
        varchar(40) departure_at "nullable"
        varchar(40) arrival_at "nullable"
        integer duration_minutes "nullable"
        integer stops "nullable"
    }

    package_hotels {
        bigint package_id PK,FK
        bigint hotel_id PK,FK
        smallint nights
        timestamptz created_at
        timestamptz updated_at
        integer display_order
        float8 latitude "nullable"
        float8 longitude "nullable"
        time start_time "nullable"
        text description "nullable"
        text photo_urls "nullable"
    }

    package_activities {
        bigint package_id PK,FK
        bigint activity_id PK,FK
        smallint day_number
        timestamptz created_at
        timestamptz updated_at
        integer display_order
        float8 latitude "nullable"
        float8 longitude "nullable"
        time start_time "nullable"
        text description "nullable"
        text photo_urls "nullable"
    }

    package_days {
        bigint package_id FK
        smallint day_number
        varchar(160) title "nullable"
        text body "nullable"
    }
```

## 4. Bookings, payments and reviews

[Open Figure 4 as SVG](figures/v1.5/er-booking.svg)

A booking can survive account deletion. Each payment attempt belongs to a booking. A booking supports at most one review. The author and the moderator reference users in different roles.

```mermaid
erDiagram
    users |o..o{ bookings : "places"
    bookings ||..o{ payments : "has attempts"
    bookings ||..o| reviews : "supports"
    hotels |o..o{ reviews : "reviewed in"
    users ||..o{ reviews : "writes"
    users |o..o{ reviews : "moderates"

    bookings {
        bigint id PK
        varchar(20) booking_number UK
        bigint user_id FK "nullable"
        varchar(20) item_type
        bigint hotel_id "nullable"
        bigint package_id "nullable"
        text external_offer_id "nullable"
        varchar(20) status
        smallint traveler_count
        date service_start_date
        date service_end_date
        numeric total_amount "numeric(12,2)"
        varchar(3) currency
        jsonb snapshot_details "nullable"
        timestamptz expires_at
        timestamptz cancelled_at "nullable"
        integer version
        timestamp created_at
        timestamp updated_at
        varchar(30) status_reason "nullable"
        varchar(36) starting_option_key "nullable"
        jsonb fare_conditions "nullable"
        timestamptz deleted_by_user_at "nullable"
        integer user_sort_order "nullable"
    }

    payments {
        bigint id PK
        bigint booking_id FK
        varchar(30) gateway
        varchar(255) gateway_payment_id "nullable"
        varchar(255) token
        varchar(255) payment_transaction_id "nullable"
        varchar(20) fraud_status "nullable"
        numeric amount "numeric(12,2)"
        numeric refund_amount "numeric(12,2), nullable"
        varchar(3) currency
        varchar(20) status
        timestamptz paid_at "nullable"
        varchar(255) gateway_refund_id "nullable"
        timestamptz refunded_at "nullable"
        timestamp created_at
        timestamp updated_at
    }

    reviews {
        bigint id PK
        bigint user_id FK
        bigint booking_id FK,UK
        bigint hotel_id FK "nullable"
        bigint package_id "nullable"
        smallint rating
        text comment
        varchar(20) status
        bigint deleted_by FK "nullable"
        timestamptz deleted_at "nullable"
        timestamp created_at
        timestamp updated_at
    }
```

### Uploaded pictures

[Open uploaded pictures as SVG](figures/v1.5/er-uploads.svg)

```mermaid
erDiagram
    users |o..o{ uploaded_pictures : "uploads"
    uploaded_pictures {
        varchar(60) name PK
        varchar(30) content_type
        bytea data
        integer size_bytes
        bigint owner_id FK "nullable"
        timestamptz created_at
    }
```

## 5. Personal itineraries

[Open Figure 5 as SVG](figures/v1.5/er-itinerary.svg)

The database allows a trip to exist before its days are inserted. Items belong to a day and may link to a booking, a hotel or an activity. A booking draft can be stored before a booking exists.

```mermaid
erDiagram
    users ||..o{ trips : "owns"
    trips ||..o{ trip_days : "contains"
    trip_days ||..o{ itinerary_items : "contains"
    bookings |o..o{ itinerary_items : "linked to"
    hotels |o..o{ itinerary_items : "linked to"
    activities |o..o{ itinerary_items : "linked to"

    trips {
        bigint id PK
        bigint user_id FK
        varchar(255) title
        varchar(255) destination
        date start_date
        date end_date
        timestamptz created_at
        timestamptz updated_at
    }

    trip_days {
        bigint id PK
        bigint trip_id FK
        smallint day_number
        date day_date
        timestamptz created_at
        timestamptz updated_at
    }

    itinerary_items {
        bigint id PK
        bigint trip_day_id FK
        varchar(16) item_type
        bigint booking_id FK "nullable"
        bigint hotel_id FK "nullable"
        bigint activity_id FK "nullable"
        varchar(255) title "nullable"
        time start_time "nullable"
        text notes "nullable"
        smallint position
        timestamptz created_at
        timestamptz updated_at
        text booking_draft "nullable"
    }
```

## 6. What PostgreSQL enforces

### Keys and storage

The v1.4 counts (24 primary keys, 13 additional unique constraints and 47 checks) describe only the earlier migration baseline. Newer migrations add keys and checks and drop two payment uniqueness constraints; current totals have not been independently counted.

| Table | Composite uniqueness beyond the primary keys shown in the diagrams |
| --- | --- |
| `hotels` | A provider's `external_id` is unique within its `source`. |
| `package_days` | `UNIQUE (package_id, day_number)`. Both columns are required. This is the only application table without a declared primary key. |
| `trip_days` | `UNIQUE (trip_id, day_number)`. |
| `reviews` | `UNIQUE (user_id, hotel_id)` and `UNIQUE (user_id, package_id)`. The separate unique booking key also applies. |

- **Identifiers.** `users`, `roles`, `hotels`, `amenities`, `bookings`, `payments` and `reviews` use sequence-backed `bigserial` IDs. Other generated IDs use `bigint GENERATED ALWAYS AS IDENTITY`, except `landing_slides.id`, which uses `BY DEFAULT`. Join tables use the keys shown above.
- **Money.** Activities and packages pair `numeric(10,2)` with `char(3)`. Bookings and payments pair `numeric(12,2)` with `varchar(3)`. Only the first pair of tables checks for three uppercase letters. Amounts must be positive for packages and payments. Activities allow zero and reject negative values and `NaN`.
- **Dates and times.** Service dates, trip days and departures use calendar dates. Package stop times use `time`. The flight snapshot preserves `departure_at` and `arrival_at` as `varchar(40)`. Several audit timestamps, including those on `users`, `hotels`, `payments` and `reviews`, have no time zone. Some join tables have no audit columns.
- **Index coverage.** The v1.4 review found 29 of its 30 foreign keys supported by a leading index. Later migrations add indexes for starting-option bookings and uploaded-picture owners; coverage of the full schema has not been re-audited.

### Delete actions

Each entry names the **child column** that references a parent. `NO ACTION` is the PostgreSQL default where the migration omits an explicit delete clause. Application cleanup is described separately below.

| ON DELETE | Parent table | Child columns |
| --- | --- | --- |
| `SET NULL` | `users` | `bookings.user_id`, `uploaded_pictures.owner_id` |
| `RESTRICT` | `bookings` | `email_notifications.booking_id`, `payments.booking_id`, `reviews.booking_id` |
| `RESTRICT` | `users` | `email_notifications.user_id`, `password_reset_tokens.user_id`, `reviews.deleted_by`, `reviews.user_id` |
| `RESTRICT` | `amenities` | `hotel_amenities.amenity_id`, `preferred_amenities.amenity_id` |
| `RESTRICT` | `hotels` | `reviews.hotel_id` |
| `NO ACTION` | `activities` | `itinerary_items.activity_id`, `package_activities.activity_id` |
| `NO ACTION` | `bookings` | `itinerary_items.booking_id` |
| `NO ACTION` | `hotels` | `itinerary_items.hotel_id`, `package_hotels.hotel_id` |
| `NO ACTION` | `users` | `trips.user_id` |
| `CASCADE` | `hotels` | `hotel_amenities.hotel_id` |
| `CASCADE` | `trip_days` | `itinerary_items.trip_day_id` |
| `CASCADE` | `packages` | `package_activities.package_id`, `package_days.package_id`, `package_departures.package_id`, `package_flights.package_id`, `package_hotels.package_id`, `package_starting_options.package_id` |
| `CASCADE` | `user_preferences` | `preferred_amenities.user_id`, `preferred_cities.user_id` |
| `CASCADE` | `trips` | `trip_days.trip_id` |
| `CASCADE` | `users` | `user_preferences.user_id`, `user_roles.user_id` |
| `CASCADE` | `roles` | `user_roles.role_id` |

### Reference and value checks

| Area | Database rule |
| --- | --- |
| Preferences | `budget_level` is optional and ranges from 1 to 5. `travel_style` is optional and accepts `RELAX`, `CULTURE`, `ADVENTURE`, `BUSINESS` or `FAMILY`. The two lists prevent duplicate entries for the same user. |
| Catalog | Hotel stars and price levels range from 1 to 5 when set. Activity names and cities must contain a non-space character. An activity lasts at least 15 minutes. |
| Packages | Duration, departure capacity, hotel nights and activity day numbers must be positive. `featured` defaults to false. A discount, when present, is 1–90 percent. `display_order` on package entries and `flight_order` start at zero or higher. A flight ID, when set, must be positive. Flight duration and stops can be zero. |
| Map coordinates | The hotel and activity joins check latitude against −90…90 and longitude against −180…180. Both may be null. A partial pair can also pass the SQL check because a comparison to null can yield unknown. |
| Bookings | `traveler_count >= 1` and `service_end_date >= service_start_date`. The booking number is unique. `version` supports optimistic locking. See the target rules below. |
| Payments | Multiple attempts can reference one booking. Checkout tokens and gateway payment IDs can be shared across rows. A refund amount, when set, is positive and cannot exceed the payment amount. |
| Reviews | Rating 1–5, comment length 1–2,000 characters and exactly one target. `PUBLISHED` requires both deletion fields to be null. `DELETED` requires both `deleted_by` and `deleted_at`. A moderated row still occupies its unique keys. |
| Trips and items | A trip cannot end before it starts. Day numbers are positive. Item positions start at zero or higher. An item needs a nonblank title or at least one link to a booking, hotel or activity. |
| Email | Allowed types are `REGISTRATION`, `PASSWORD_RESET`, `BOOKING_CONFIRMATION`, `PAYMENT_RECEIPT`, `CANCELLATION` and `REFUND`. The database accepts `QUEUED`, `SENT` and `FAILED`. |

Booking states are `PENDING_PAYMENT`, `CONFIRMED`, `COMPLETED`, `CANCELLED` and `EXPIRED`. Payment states are `PENDING`, `SUCCEEDED`, `FAILED`, `REFUND_PENDING`, `REFUNDED` and `REFUND_FAILED`. These checks restrict stored values. The [glossary](../glossary_v1.4.md) describes transitions. The optional `bookings.status_reason` has no SQL value check.

## 7. Logical references and service behavior

### Booking and review targets

Three catalog references have **no foreign key**. They appear as ordinary columns in the diagrams. The [booking migration](../../backend/src/main/resources/db/migration/V202612020000__booking_create_bookings.sql) and [review migration](../../backend/src/main/resources/db/migration/V202612101000__reviews_create_reviews.sql) constrain target combinations.

| Logical reference | SQL rule | Application behavior |
| --- | --- | --- |
| `bookings.hotel_id` → `hotels.id` | A `HOTEL` booking excludes a package. A local hotel ID is optional. | [BookingService](../../backend/src/main/java/com/travelplatform/service/BookingService.java) accepts a local hotel ID or an external offer. If the local ID is absent it stores the hotel named in the snapshot, with the details the provider has for it. |
| `bookings.package_id` → `packages.id` | A `PACKAGE` booking needs a package ID and excludes a hotel. | The service rejects an external offer ID for packages and checks the requested departure. |
| `reviews.package_id` → `packages.id` | A review has either a hotel or a package target. Only `reviews.hotel_id` has a catalog FK. | [ReviewService](../../backend/src/main/java/com/travelplatform/service/ReviewService.java) checks ownership and a completed booking, then derives the target from the booking. |

For `FLIGHT` bookings both local IDs must be null. The service requires an external offer ID. `bookings.snapshot_details` is JSONB. The separate `package_flights` rows preserve selected flight details, including offer identifiers and times. There is no local `flights` table.

### Account lifecycle

The [account deletion migration](../../backend/src/main/resources/db/migration/V202612200500__bookings_keep_after_user_delete.sql) makes `bookings.user_id` nullable. The database can clear this link on deletion regardless of booking status. The policy for **which accounts can be deleted** lives in [AdminService](../../backend/src/main/java/com/travelplatform/service/AdminService.java).

1. The admin operation rejects self-deletion, administrator accounts and users with `PENDING_PAYMENT` or `CONFIRMED` bookings.
2. It removes trips, authored reviews, email records and reset tokens, and attempts to clear moderator references. For a deleted review, clearing `deleted_by` alone would violate the deletion check. Administrator accounts are excluded from this operation.
3. It detaches retained bookings and deletes the user. The database cascades user-role links and preferences. Payments remain linked to their bookings. Deactivation instead changes `is_active`.

### Capacity, pricing and presentation

- **Departure inventory.** [PackageCapacityService](../../backend/src/main/java/com/travelplatform/service/PackageCapacityService.java) checks active, future departures and calculates remaining seats from bookings. Starting options have individual capacity; `bookings.starting_option_key` is a logical reference, not a foreign key. Cancelling or expiring a booking releases its seats.
- **Package content.** The old flight text fields remain on `packages` alongside the flight snapshots. `flight_order` participates in the flight key. `display_order` orders entries across the itinerary. Photos on hotel and activity entries are newline-separated URLs in `text`. [TravelPackage](../../backend/src/main/java/com/travelplatform/entity/TravelPackage.java) calculates the discounted price per person.
- **Hotel catalog.** Hotels live at the provider. A row is written when a search page shows the hotel or when a booking or a package uses it. This replaces v1.3 decision 2, which stored a hotel only once it was needed. [HotelCatalogService](../../backend/src/main/java/com/travelplatform/service/HotelCatalogService.java) adds missing values to existing rows and never overwrites others, except `price_level`: it compares a hotel with the other hotels of one search, so a newer search replaces it. It stays null when there was nothing to compare with. Seeded hotels that stand in for an unavailable provider are not stored by a search.
- **Recommendations.** Budget level 1 represents the lowest fifth and 5 the highest. [PriceLevels](../../backend/src/main/java/com/travelplatform/service/recommendation/PriceLevels.java) compares daily package prices. The [recommendation service](../../backend/src/main/java/com/travelplatform/service/recommendation/RecommendationService.java) uses comparable prices in the configured currency. Hotel price levels are stored. Package prices are compared after the discount. Items without any similarity follow in popular order and are not marked as personal. Recommendation scores, popularity, average ratings and remaining seats are computed.
- **Images.** The nullable `hotels.main_photo_url`, `hotels.thumbnail_url` and `packages.cover_image_url` are all `varchar(500)`. Slides require `image_url`. [UploadService](../../backend/src/main/java/com/travelplatform/service/UploadService.java) stores uploaded pictures in `uploaded_pictures` (migration `V202612232200`) and returns an address under `/uploads/`. A picture has at most 2 MB, a traveller 30 pictures and the table 300 MB. Deleting the account clears `owner_id` and keeps the picture.
- **Personal itinerary.** The item types are `FLIGHT`, `HOTEL` and `ACTIVITY`. Only flights and stays may reference a booking. The hotel and activity links must match the item type. [Booking drafts](../../backend/src/main/resources/db/migration/V202612192200__itinerary_items_add_booking_draft.sql) store JSON as `text`. A draft alone does not satisfy the title-or-link check.

## 8. Decision history and verification

The [v1.3 decisions](er-diagram_v1.3.md) remain a historical record. This revision records the implementation for design review.

| Earlier decision | Implementation through V202612200600 |
| --- | --- |
| 4, 5 and 22 | Ordered flight rows supplement the flight text fields. Per-date capacity supersedes the original assumption of unlimited seats. |
| 14 | The [auth migration](../../backend/src/main/resources/db/migration/V1__init_auth_schema.sql) seeds `ROLE_USER` and `ROLE_ADMIN`. Role membership uses the join table. There is no `users.role` column. |
| 15 | Deactivation and restricted permanent deletion coexist. |
| 16 and 17 | Booking references, versions and payment gateway fields are implemented. A gateway callback does not imply a separate database event table. |
| 18–21 | Preferences and email outcomes are stored. The database allows `QUEUED` even though the synchronous delivery path records the outcome. |

**Reproduction.** Use an empty PostgreSQL 16 database, run Flyway through `V202612232200`, run validation and inspect the `public` schema. The original v1.4 review validated only the first 26 migrations. This revision does not assert that later migrations were run on an isolated or deployed database.

The [dev](../../backend/src/main/resources/application-dev.yml) and [prod](../../backend/src/main/resources/application-prod.yml) profiles enable Flyway and Hibernate validation. The default [test profile](../../backend/src/main/resources/application-test.yml) uses H2 with Hibernate schema creation and Flyway disabled. [PostgresTestBase](../../backend/src/test/java/com/travelplatform/support/PostgresTestBase.java) overrides those defaults for PostgreSQL integration tests.

## Historical figures

The [v1.3 archive](er-diagram_v1.3.md) preserves earlier PNGs. The [v1.4 SVGs](figures/v1.4/) are historical; they do not represent the two newer tables or later field changes.

[Overview](figures/v1.3/er-fig1-overview.png) · [Accounts](figures/v1.3/er-fig2-accounts.png) · [Catalog](figures/v1.3/er-fig3-catalog.png) · [Bookings](figures/v1.3/er-fig4-booking.png) · [Itineraries](figures/v1.3/er-fig5-itinerary.png)
