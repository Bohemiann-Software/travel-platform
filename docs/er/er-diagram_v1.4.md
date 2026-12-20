# Shahrud — ER model v1.4

**20 December 2026 · WBS-13.2 · Implementation review draft**

This revision documents the PostgreSQL schema through `V202612200600`. The [Flyway migrations](../../backend/src/main/resources/db/migration/) define the physical schema. [Glossary v1.3](../glossary_v1.3.md) defines domain terms. This revision is open for review against [FR-59 and SC-13](../requirements-spec-v1.2.md).

A clean PostgreSQL 16 database built from all 26 migrations contains **25 application tables, 220 columns and 30 foreign keys**. These counts exclude Flyway's history table. The final migration seeds landing slides. The preceding migration makes the booking owner optional.

## Changes since [v1.3](er-diagram_v1.3.md)

- Accounts use `roles` and `user_roles`. Finished bookings can outlive their owners.
- Packages now include flight snapshots, ordered stops, day text, photo URLs, map locations, featured placement, discounts and a cover image. Departure dates and capacities remain per package.
- `landing_slides` stores home page content independently. Itinerary items can hold booking drafts.
- The diagrams distinguish enforced foreign keys from application references. The migrations create no `webhook_events` table.

## Reading the diagrams

Each line represents a PostgreSQL foreign key. A solid line means the child primary key includes the foreign key. Other foreign keys use dashed lines. The circle at an end means zero is allowed, a bar means one and a fork means many. The diagrams show what the database permits.

In each table, `PK` marks a primary key or part of a composite primary key, `FK` a foreign key and `UK` a single-column unique constraint. Only columns marked **nullable** can contain SQL nulls. Numeric precision and scale appear in the comment column. `float8` means double precision. `timestamp` and `time` have no time zone. `timestamptz` includes time zone handling.

## 1. Relationship overview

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
    bookings |o..o{ email_notifications : "concerns"
    landing_slides
```

## 2. Accounts, preferences and notifications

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

The package owns the departure schedule and the ordered flight, hotel and activity entries. Day text belongs to the package. A day number alone does not link an entry to a day row.

```mermaid
erDiagram
    packages ||--o{ package_departures : "offers"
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
    }

    payments {
        bigint id PK
        bigint booking_id FK
        varchar(30) gateway
        varchar(255) gateway_payment_id UK "nullable"
        varchar(255) token UK
        varchar(255) payment_transaction_id "nullable"
        varchar(20) fraud_status "nullable"
        numeric amount "numeric(12,2)"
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

## 5. Personal itineraries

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
