# ER Diagram v1.3 — Travel and Tourism Planning & Booking Platform

> [!WARNING]
> This draft is archived. [ER model v1.4](er-diagram_v1.4.md) supersedes it. Use the v1.4 model and its SVG figures for the Design Specification.

**Activity:** WBS-13.2 — ER diagram v1, team review and freeze
**Owner:** Deniz Sipahi (Data/Database Lead)
**Status:** Archived draft, superseded by v1.4
**Based on:** Project Plan v1.1, Glossary v1.1, ER diagram v1.2

This document preserves the v1.3 design decisions. The five PNGs in `figures/v1.3/` are historical illustrations.

## Changes since v1.2 (2026-11-20)

| Change | Where | Figures |
| --- | --- | --- |
| `user_preferences.travel_style` gets five fixed values and a `CHECK` (decision 18) | Diagram, constraints, "Value meanings" | [Archived Figure 2](figures/v1.3/er-fig2-accounts.png) |
| `user_preferences.budget_level` gets a defined meaning and a `CHECK` (decision 19) | Constraints, "Value meanings" | none (Figure 2 already shows `1–5`) |
| Price level rule for packages (computed) and a suggested rule for hotels (decision 20) | "Value meanings", "Not stored" | none |
| Emails are sent synchronously; `QUEUED` stays allowed but unused (decision 21) | Decisions | none |
| Proposed amenity reference list | "Value meanings", open items | none |
| Open items updated: travel style and budget meaning, `QUEUED`, booking expiry | Open items | none |

Figures 1, 3, 4 and 5 are unchanged.

## Figures

| Figure | Content |
| --- | --- |
| [Figure 1 — Overview](figures/v1.3/er-fig1-overview.png) | Main entities and relationships, no attributes |
| [Figure 2 — Accounts, preferences and notifications](figures/v1.3/er-fig2-accounts.png) | D-01, D-09, D-10 |
| [Figure 3 — Catalog](figures/v1.3/er-fig3-catalog.png) | D-03, D-04 |
| [Figure 4 — Booking, payment and reviews](figures/v1.3/er-fig4-booking.png) | D-06, D-07, D-11 |
| [Figure 5 — Itinerary planner](figures/v1.3/er-fig5-itinerary.png) | D-05 |

![Figure 1 — Overview](figures/v1.3/er-fig1-overview.png)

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
    packages ||--o{ package_departures : "offers"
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
        varchar identity_number "optional, required before payment (iyzico)"
        varchar address "optional, required before payment (iyzico)"
        varchar city "optional, required before payment (iyzico)"
        varchar country "optional, required before payment (iyzico)"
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
        smallint budget_level "1-5, optional; see Value meanings"
        varchar travel_style "RELAX | CULTURE | ADVENTURE | BUSINESS | FAMILY, optional"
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
        varchar code UK "UPPER_SNAKE_CASE, seeded list"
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
    package_departures {
        bigint package_id PK, FK
        date departure_date PK
        integer capacity "maximum travelers"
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
| `users` | `CHECK (role IN ('USER','ADMIN'))`; `is_active boolean NOT NULL DEFAULT true`; `phone_number`, `identity_number`, `address`, `city`, `country` are nullable on `users` |
| `user_preferences` | `CHECK (budget_level BETWEEN 1 AND 5)`; `CHECK (travel_style IN ('RELAX','CULTURE','ADVENTURE','BUSINESS','FAMILY'))`. Both columns are nullable: a user may save only some preferences. |
| `amenities` | `UNIQUE (code)`; codes are `UPPER_SNAKE_CASE`. The reference list is loaded by a seed migration; a new code needs a new migration. |
| `hotels` | `UNIQUE (source, external_id)` |
| `bookings` | `CHECK` on `status` (glossary 4.1). Exclusive arc: `item_type = 'FLIGHT'` → `hotel_id` and `package_id` null; `'HOTEL'` → only `hotel_id` set; `'PACKAGE'` → only `package_id` set. `traveler_count >= 1`. `service_end_date >= service_start_date`. `booking_number varchar(20) NOT NULL UNIQUE`. `version integer NOT NULL DEFAULT 0` (JPA `@Version`). |
| `payments` | `CHECK` on `status` (glossary 4.2). At most one `SUCCEEDED` payment per booking: partial unique index on `booking_id` where `status IN ('SUCCEEDED','REFUND_PENDING','REFUNDED','REFUND_FAILED')`. `UNIQUE (token)`. |
| `webhook_events` | `UNIQUE (gateway_event_id)` — a replayed webhook is ignored (glossary "Webhook replay"). |
| `reviews` | `CHECK (rating BETWEEN 1 AND 5)`; `CHECK` on `status` (glossary 4.4); exactly one of `hotel_id`, `package_id` is set; `UNIQUE (user_id, hotel_id)` and `UNIQUE (user_id, package_id)` — a deleted review still blocks a new one; `UNIQUE (booking_id)`. The review target must equal the booking's hotel or package, and the booking must be `COMPLETED` (checked in the service layer). |
| `trip_days` | `UNIQUE (trip_id, day_number)` |
| `email_notifications` | `CHECK` on `type` (`REGISTRATION`, `PASSWORD_RESET`, `BOOKING_CONFIRMATION`, `PAYMENT_RECEIPT`, `CANCELLATION`, `REFUND`) and on `status` |

## Value meanings

### Budget level (`user_preferences.budget_level`)

| Level | Label | Meaning |
| --- | --- | --- |
| 1 | Budget | Among the cheapest fifth of our offers of that type |
| 2 | Economy | The second fifth |
| 3 | Mid-range | The middle fifth |
| 4 | Upscale | The fourth fifth |
| 5 | Luxury | Among the most expensive fifth of our offers of that type |

The levels are relative to the offers in our own database, not fixed amounts of money. They stay meaningful with any currency, with price changes, and with a small demo catalog. The recommender compares a user's budget level with an item's price level on the same 1–5 scale.

### Price level of packages and hotels

- **Package** (computed by the recommender, not stored). Daily price = `price_per_person / duration_days`, so a long trip is not rated expensive only because its total is high. With *n* active packages, a package whose daily price is higher than that of *c* active packages gets level `1 + floor(5 × c / n)`. Packages with the same daily price get the same level. Example: five packages with daily prices 800, 1200, 1500, 2500 and 4000 get levels 1, 2, 3, 4 and 5; with ten packages, two share each level.
- **Hotel** (`hotels.price_level`, stored, filled by the hotels module). Suggested: the same rule on the nightly room price, so hotel and package levels mean the same thing to the user. Open item for İnci.

### Travel style (`user_preferences.travel_style`)

| Value | Meaning | Amenity hints used by the recommender |
| --- | --- | --- |
| `RELAX` | Rest and comfort: beach, pool, spa | `SPA`, `POOL` |
| `CULTURE` | Museums, history, city sightseeing | none |
| `ADVENTURE` | Outdoor and active trips | none |
| `BUSINESS` | Work trips | `WIFI`, `AIRPORT_SHUTTLE` |
| `FAMILY` | Travelling with children | `POOL`, `PARKING` |

Hotels and packages have no style column, so a travel style changes rankings only through its amenity hints. `CULTURE` and `ADVENTURE` are stored and shown but do not change rankings until packages or activities get a category (not planned).

### Amenity reference list (proposed)

| Code | Name |
| --- | --- |
| `WIFI` | Wi-Fi |
| `PARKING` | Parking |
| `POOL` | Swimming pool |
| `BREAKFAST` | Breakfast included |
| `GYM` | Fitness centre |
| `SPA` | Spa |
| `RESTAURANT` | Restaurant |
| `AIR_CONDITIONING` | Air conditioning |
| `PET_FRIENDLY` | Pets allowed |
| `AIRPORT_SHUTTLE` | Airport shuttle |

The hotels module maps the travel API's amenity codes to these codes. Codes that have no match are ignored.

## Not stored (computed or external)

- **Flights** — come from the travel API; a flight exists in our database only as a booking with `item_type = 'FLIGHT'` and its price snapshot.
- **Room options** — kept inside `bookings.snapshot_details`.
- **Card data** — never reaches our servers (hosted checkout).
- **Admin statistics, average rating, recommendation scores** — computed with queries and in the recommendation service.
- **Package price level** — computed by the recommendation service (see "Value meanings").
- **Refunds** — one full refund per payment, stored as columns and a status on `payments`; no separate refund table.

## Decisions recorded for this version (2026-11-01)

1. One booking holds exactly one flight, hotel, or package (no cart).
2. Hotels are stored locally on first booking, review, or package use, keyed by `(source, external_id)`.
3. Activities are an admin-managed catalog; itinerary items may also be free text.
4. Packages link to hotels and activities through `package_hotels` and `package_activities`; the package flight is described by text columns.
5. Packages have a fixed price per person; the traveler picks the start date; no capacity (superseded by decision 22).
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

Added 2026-11-20, for the recommendation and email modules (Deniz):

18. `user_preferences.travel_style` has five values: `RELAX`, `CULTURE`, `ADVENTURE`, `BUSINESS`, `FAMILY`. The recommender uses them only through amenity hints (see "Value meanings").
19. `user_preferences.budget_level` (1–5) is relative to our own offers: 1 = among the cheapest fifth, 5 = among the most expensive fifth. It is compared with the item's price level on the same scale.
20. A package's price level is computed from its daily price (`price_per_person / duration_days`) as its fifth among active packages; it is not stored. The same rule is suggested for `hotels.price_level`.
21. Emails are sent synchronously: in the same request, after the caller's transaction has committed, with a short SMTP timeout, and logged as `SENT` or `FAILED`. A mail failure never fails the caller's action. `QUEUED` stays an allowed value (glossary v1.1, FR-54) but is not used, so the glossary does not have to change.

Added 2026-12-15, for package departure scheduling:

22. A package can offer multiple departure dates, each with a maximum traveler capacity. It remains active while at least one departure date is in the future and is automatically deactivated when its final departure date arrives. Booking must separately enforce the remaining capacity for the selected date.

## Open items to confirm

- Roles: Murat's merged code (`V1__init_auth_schema.sql` on `main`) uses `roles` and `user_roles` tables with `ROLE_USER` / `ROLE_ADMIN`. The ER keeps one `users.role` column with `USER` / `ADMIN` (decision 14). The team has not agreed yet (2026-11-20); this blocks the freeze — Murat, Deniz.
- Webhook idempotency key: the iyzico webhook has no separate event ID in its signature. If Anıl confirms this, `webhook_events.gateway_event_id` is replaced by `UNIQUE (payment_id, event_type, status)` (changes Figure 4) — Anıl.
- `booking_number` format (for example a prefix plus date plus random part) and who generates it — Anıl.
- `fraud_status` values and handling: which value lets a payment become `SUCCEEDED`, and what happens to a payment under review — Anıl.
- Booking expiry time: Anıl's unmerged booking branch uses 30 minutes (`booking.payment-window-minutes`); confirm when it is merged — Anıl.
- Hotel columns depend on the travel API Berkay chooses (WBS-2.1); flight arrival date and local times are needed for `service_end_date` — Berkay.
- `hotels.price_level`: use the same "fifth" rule as packages on the nightly price (decision 20)? — İnci.
- Amenity reference list (10 codes, "Value meanings"): check it against the amenity codes of the chosen travel API — Deniz, Berkay, İnci.
- Glossary entries for the travel style values and the budget level meaning (decisions 18, 19) — Cumali.
- Images on hotel, package or activity pages (no image column yet) — İnci.
- Password reset token lifetime; decision log location; PostgreSQL version in Docker Compose — Murat.

Resolved:
- Primary keys are `bigint` (auth code and `V1` migration).
- No email verification (Glossary v1.1; the register endpoint returns a token at once).
- Payment gateway is iyzico (Anıl's review); refunds use `payments.payment_transaction_id`.
- Users can be deactivated (`is_active`, decision 15).
- Glossary v1.1 settles email status and type values, item type values, hotel record, admin cancellation, `EXPIRED`, review rules and the Amadeus example; the remaining glossary fixes are in the same pull request as this change.
- Travel style values and the budget level meaning (decisions 18, 19, 2026-11-20).
- Emails are sent synchronously; `QUEUED` is kept but unused (decision 21, 2026-11-20).
