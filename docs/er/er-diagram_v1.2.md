# ER Diagram v1 — Travel and Tourism Planning & Booking Platform

**Activity:** WBS-13.2 — ER diagram v1, team review and freeze
**Owner:** Deniz Sipahi (Data/Database Lead)
**Status:** v1 draft for team review — not frozen yet
**Based on:** Project Plan v1.1, Glossary v1.1

This file is the editable source of the data model. The five figures in `figures/` draw the same model for the reports. If the two ever disagree, this file wins; change it through a pull request and the decision log (risk R-06).

## Figures

| Figure | Content |
| --- | --- |
| [Figure 1 — Overview](figures/er-fig1-overview.png) | Main entities and relationships, no attributes |
| [Figure 2 — Accounts, preferences and notifications](figures/er-fig2-accounts.png) | D-01, D-09, D-10 |
| [Figure 3 — Catalog](figures/er-fig3-catalog.png) | D-03, D-04 |
| [Figure 4 — Booking, payment and reviews](figures/er-fig4-booking.png) | D-06, D-07, D-11 |
| [Figure 5 — Itinerary planner](figures/er-fig5-itinerary.png) | D-05 |

![Figure 1 — Overview](figures/er-fig1-overview.png)

## Conventions

- Table names are `snake_case` and plural; entity names in prose follow the glossary (Booking, Trip, Day, Itinerary item).
- Primary keys are `bigint generated always as identity` unless the API conventions (WBS-13.4) choose UUIDs.
- Every table has `created_at timestamptz`; tables that are edited also have `updated_at timestamptz`. They are shown for `users`, `bookings` and `payments`; elsewhere they are left out of the diagram to save space.
- Instants (`*_at`) are `timestamptz` in UTC. Calendar dates (check-in, trip day, service dates) are `date` without a time zone.
- Money is `numeric(10,2)` plus `currency char(3)`. One currency for the whole system.
- Status and type columns are `varchar` with a `CHECK` constraint holding the exact glossary values (no PostgreSQL `ENUM`).
- Every foreign key column has an index. Bookings, payments and reviews are never cascade-deleted (`ON DELETE RESTRICT`).
- Java code uses `Instant` (or `OffsetDateTime`) for `timestamptz` columns and `LocalDate` for `date` columns, never `LocalDateTime` for instants.
- Flyway migrations are named `V<yyyyMMddHHmm>__<module>_<description>.sql` (for example `V202611071530__booking_create_bookings.sql`). The first auth migration keeps `V1__`. A migration may be changed until it is merged into `main`; after that it is never edited and a new migration is added.
- Flyway runs against PostgreSQL in every profile (dev, test, prod) and Hibernate uses `ddl-auto: validate`, so the D-13 check ("schema built from migrations matches the frozen ER") runs on every build. `baseline-on-migrate` stays off.

## Diagram

```mermaid
erDiagram
    users ||--o{ password_reset_tokens : "requests"
    users ||--o| user_preferences : "has"
    user_preferences ||--o{ preferred_cities : "lists"
    user_preferences ||--o{ preferred_amenities : "lists"
    amenities ||--o{ preferred_amenities : "chosen in"

    hotels ||--o{ hotel_amenities : "offers"
    amenities ||--o{ hotel_amenities : "found in"
    packages ||--o{ package_hotels : "includes"
    hotels ||--o{ package_hotels : "used in"
    packages ||--o{ package_activities : "includes"
    activities ||--o{ package_activities : "used in"

    users ||--o{ bookings : "places"
    hotels |o--o{ bookings : "booked as"
    packages |o--o{ bookings : "booked as"
    bookings ||--o{ payments : "paid by"
    payments ||--o{ webhook_events : "confirmed by"

    users ||--o{ reviews : "writes"
    users |o--o{ reviews : "deletes (admin)"
    bookings ||--o| reviews : "proves"
    hotels |o--o{ reviews : "about"
    packages |o--o{ reviews : "about"

    users ||--o{ trips : "plans"
    trips ||--|{ trip_days : "has"
    trip_days ||--o{ itinerary_items : "contains"
    bookings |o--o{ itinerary_items : "linked to"
    hotels |o--o{ itinerary_items : "linked to"
    activities |o--o{ itinerary_items : "linked to"

    users ||--o{ email_notifications : "receives"
    bookings |o--o{ email_notifications : "about"

    users {
        bigint id PK
        varchar email UK
        varchar password_hash "salted hash only"
        varchar first_name
        varchar last_name
        varchar phone_number "optional"
        varchar role "USER | ADMIN"
        boolean is_active "false = cannot log in"
        timestamptz created_at
        timestamptz updated_at
    }
    password_reset_tokens {
        bigint id PK
        bigint user_id FK
        varchar token_hash UK "never the raw token"
        timestamptz expires_at
        timestamptz used_at "null until used; single use"
    }
    user_preferences {
        bigint user_id PK, FK
        smallint budget_level "1-5"
        varchar travel_style
        timestamptz updated_at
    }
    preferred_cities {
        bigint user_id PK, FK
        varchar city PK
    }
    preferred_amenities {
        bigint user_id PK, FK
        bigint amenity_id PK, FK
    }
    amenities {
        bigint id PK
        varchar code UK
        varchar name
    }
    hotels {
        bigint id PK
        varchar source "travel API name or LOCAL"
        varchar external_id "UK together with source"
        varchar name
        varchar city
        varchar country
        smallint stars
        smallint price_level "1-5, recommender feature"
    }
    hotel_amenities {
        bigint hotel_id PK, FK
        bigint amenity_id PK, FK
    }
    activities {
        bigint id PK
        varchar name
        varchar city
        text description
        int duration_minutes
        numeric price
        char currency
        boolean active "soft delete"
    }
    packages {
        bigint id PK
        varchar title
        varchar destination
        text description
        smallint duration_days
        numeric price_per_person
        char currency
        varchar flight_origin
        varchar flight_destination
        varchar airline
        boolean active "soft delete"
    }
    package_hotels {
        bigint package_id PK, FK
        bigint hotel_id PK, FK
        smallint nights
    }
    package_activities {
        bigint package_id PK, FK
        bigint activity_id PK, FK
        smallint day_number
    }
    bookings {
        bigint id PK
        varchar booking_number UK "max 20 characters, shown to the traveler"
        bigint user_id FK
        varchar item_type "FLIGHT | HOTEL | PACKAGE"
        bigint hotel_id FK "set only for HOTEL"
        bigint package_id FK "set only for PACKAGE"
        varchar external_offer_id "travel API offer, FLIGHT and HOTEL"
        varchar status "PENDING_PAYMENT | CONFIRMED | COMPLETED | CANCELLED | EXPIRED"
        smallint traveler_count
        date service_start_date
        date service_end_date "COMPLETED after this date"
        numeric total_amount "price snapshot"
        char currency
        jsonb snapshot_details "display details copied at booking time"
        timestamptz expires_at "EXPIRED if unpaid after this"
        timestamptz cancelled_at
        int version "optimistic locking, default 0"
        timestamptz created_at
        timestamptz updated_at
    }
    payments {
        bigint id PK
        bigint booking_id FK
        varchar gateway
        varchar gateway_payment_id UK
        varchar token UK "iyzico checkout form token"
        varchar payment_transaction_id "iyzico item transaction, used for refunds"
        varchar fraud_status "raw value from the gateway"
        numeric amount
        char currency
        varchar status "PENDING | SUCCEEDED | FAILED | REFUND_PENDING | REFUNDED | REFUND_FAILED"
        timestamptz paid_at
        varchar gateway_refund_id
        timestamptz refunded_at
        timestamptz created_at
        timestamptz updated_at
    }
    webhook_events {
        bigint id PK
        bigint payment_id FK
        varchar gateway_event_id UK "replay is ignored"
        varchar event_type
        timestamptz received_at
    }
    reviews {
        bigint id PK
        bigint user_id FK "author"
        bigint booking_id FK, UK "COMPLETED booking"
        bigint hotel_id FK "exactly one of hotel_id, package_id"
        bigint package_id FK
        smallint rating "1-5"
        text comment
        varchar status "PUBLISHED | DELETED"
        bigint deleted_by FK "admin user"
        timestamptz deleted_at
        timestamptz created_at
    }
    trips {
        bigint id PK
        bigint user_id FK
        varchar title
        varchar destination
        date start_date
        date end_date
    }
    trip_days {
        bigint id PK
        bigint trip_id FK
        smallint day_number "UK together with trip_id"
        date day_date
    }
    itinerary_items {
        bigint id PK
        bigint trip_day_id FK
        varchar item_type "FLIGHT | HOTEL | ACTIVITY"
        bigint booking_id FK "optional"
        bigint hotel_id FK "optional"
        bigint activity_id FK "optional"
        varchar title "free text when nothing is linked"
        time start_time
        text notes
        smallint position
    }
    email_notifications {
        bigint id PK
        bigint user_id FK
        bigint booking_id FK "optional"
        varchar type
        varchar recipient
        varchar status "QUEUED | SENT | FAILED"
        timestamptz sent_at
        text error_message
    }
```

## Constraints the diagram cannot show

| Table | Constraint |
| --- | --- |
| `users` | `CHECK (role IN ('USER','ADMIN'))`; `is_active boolean NOT NULL DEFAULT true`; `phone_number` is nullable |
| `hotels` | `UNIQUE (source, external_id)` |
| `bookings` | `CHECK` on `status` (glossary 4.1). Exclusive arc: `item_type = 'FLIGHT'` → `hotel_id` and `package_id` null; `'HOTEL'` → only `hotel_id` set; `'PACKAGE'` → only `package_id` set. `traveler_count >= 1`. `service_end_date >= service_start_date`. `booking_number varchar(20) NOT NULL UNIQUE`. `version integer NOT NULL DEFAULT 0` (JPA `@Version`). |
| `payments` | `CHECK` on `status` (glossary 4.2). At most one `SUCCEEDED` payment per booking: partial unique index on `booking_id` where `status IN ('SUCCEEDED','REFUND_PENDING','REFUNDED','REFUND_FAILED')`. `UNIQUE (token)`. |
| `webhook_events` | `UNIQUE (gateway_event_id)` — a replayed webhook is ignored (glossary "Webhook replay"). |
| `reviews` | `CHECK (rating BETWEEN 1 AND 5)`; `CHECK` on `status` (glossary 4.4); exactly one of `hotel_id`, `package_id` is set; `UNIQUE (user_id, hotel_id)` and `UNIQUE (user_id, package_id)` — a deleted review still blocks a new one; `UNIQUE (booking_id)`. The review target must equal the booking's hotel or package, and the booking must be `COMPLETED` (checked in the service layer). |
| `trip_days` | `UNIQUE (trip_id, day_number)` |
| `email_notifications` | `CHECK` on `type` (`REGISTRATION`, `PASSWORD_RESET`, `BOOKING_CONFIRMATION`, `PAYMENT_RECEIPT`, `CANCELLATION`, `REFUND`) and on `status` |

## Not stored (computed or external)

- **Flights** — come from the travel API; a flight exists in our database only as a booking with `item_type = 'FLIGHT'` and its price snapshot.
- **Room options** — kept inside `bookings.snapshot_details`.
- **Card data** — never reaches our servers (hosted checkout).
- **Admin statistics, average rating, recommendation scores** — computed with queries and in the recommendation service.
- **Refunds** — one full refund per payment, stored as columns and a status on `payments`; no separate refund table.

## Decisions recorded for this version (2026-11-01)

1. One booking holds exactly one flight, hotel, or package (no cart).
2. Hotels are stored locally on first booking, review, or package use, keyed by `(source, external_id)`.
3. Activities are an admin-managed catalog; itinerary items may also be free text.
4. Packages link to hotels and activities through `package_hotels` and `package_activities`; the package flight is described by text columns.
5. Packages have a fixed price per person; the traveler picks the start date; no capacity.
6. Bookings store `traveler_count` only; no traveler names.
7. Password reset tokens are stored hashed and single-use; no email verification. (User disabling: replaced by decision 15.)
8. Itinerary items are typed, with optional links to a booking, a hotel, or an activity, plus free text.
9. Recommendations use stored preferences and booking history.
10. One review per user per hotel or package, ever; a hotel inside a booked package cannot be reviewed on its own.
11. Email deliveries are logged in `email_notifications`.
12. `bigint` IDs; typed snapshot columns plus `snapshot_details` JSON; packages and activities are soft-deleted; admin cancellation removed from the glossary.

Added 2026-11-07, after comparing with the auth migration (`V1__init_auth_schema.sql`, Murat's branch):

13. Users have `first_name` and `last_name` instead of `full_name` (the iyzico checkout asks for the buyer's name and surname separately), and an optional `phone_number` (Murat's template; not used for SMS).
14. Each user has exactly one role, stored in `users.role` with the glossary values `USER` and `ADMIN`. There is no `roles` or `user_roles` table. Spring Security's `ROLE_` prefix is added in code only.
15. Users have `is_active` (default `true`). An admin can deactivate and reactivate a user from the admin dashboard; a deactivated user cannot log in. Users are never deleted. This replaces "no user disabling" in decision 7.

Added 2026-11-07, after Anıl's review of the booking and payment tables:

16. Bookings have a `booking_number` (`varchar(20)`, unique): the reference shown to the traveler and used in emails and receipts. Bookings also have `version` (`integer`, default 0) for optimistic locking, so the payment webhook, a cancellation and the expiry job cannot overwrite each other's change.
17. Payments store the iyzico values: `token` (checkout form token, unique), `payment_transaction_id` (needed for refunds; one per payment, because a booking has one item) and `fraud_status` (the raw value from the gateway).

## Open items to confirm

- Roles: Murat's code uses `roles` and `user_roles` tables with `ROLE_USER` / `ROLE_ADMIN`. The ER keeps one `users.role` column with `USER` / `ADMIN` (decision 14) — Murat.
- Webhook idempotency key: the iyzico webhook has no separate event ID in its signature. If Anıl confirms this, `webhook_events.gateway_event_id` is replaced by `UNIQUE (payment_id, event_type, status)` (changes Figure 4) — Anıl.
- `booking_number` format (for example a prefix plus date plus random part) and who generates it — Anıl.
- `fraud_status` values and handling: which value lets a payment become `SUCCEEDED`, and what happens to a payment under review — Anıl.
- Booking expiry time (N minutes for `bookings.expires_at`) — Anıl.
- Hotel columns depend on the travel API Berkay chooses (WBS-2.1); flight arrival date and local times are needed for `service_end_date` — Berkay.
- Images on hotel, package or activity pages (no image column yet) — İnci.
- Password reset token lifetime; decision log location; PostgreSQL version in Docker Compose — Murat.
- Allowed `user_preferences.travel_style` values and the meaning of budget levels 1–5; then add a `CHECK` constraint — Deniz.
- `QUEUED` in `email_notifications.status` is needed only if emails are sent after the request (asynchronously) — Deniz.

Resolved:
- Primary keys are `bigint` (auth code and `V1` migration).
- No email verification (Glossary v1.1; the register endpoint returns a token at once).
- Payment gateway is iyzico (Anıl's review); refunds use `payments.payment_transaction_id`.
- Users can be deactivated (`is_active`, decision 15).
- Glossary v1.1 settles email status and type values, item type values, hotel record, admin cancellation, `EXPIRED`, review rules and the Amadeus example; the remaining glossary fixes are in the same pull request as this change.
