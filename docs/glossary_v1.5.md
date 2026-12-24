# Glossary — Shahrud

**Project:** Shahrud (Group Bohemian Software, BLG 411E)
**Activity:** WBS-13.1 — Glossary, status values and requirement templates
**Owner:** Cumali Sarı (Requirements Lead)
**Version:** 1.5
**Based on:** Project Charter v1.3, Project Plan v1.4, ER Diagram v1.5, Travel API Research v1.1 and code at `6d14962`

**Changes since v1.4:** shown-price memory, provider repricing and the configurable pending-payment deadline.

This glossary fixes the shared terms and the status values that all modules use. Every report, user story, API, database table, and test uses these terms and these exact values. If a term here conflicts with another document, this glossary wins until the team changes it through the decision log.

---

## 1. Naming and Writing Rules

- Status and role values are written in `UPPER_SNAKE_CASE` in the API, the database, and the code (for example `PENDING_PAYMENT`).
- In prose, the first letter of a domain term is lowercase unless it starts a sentence (for example "booking", "price snapshot").
- One concept has one name. Do not use synonyms in code or reports (for example always "booking", not "reservation" or "order").
- Money values carry an amount and currency code. Provider offers may use different currencies; the platform does not silently convert them.
- Instants (moments in time, such as when a booking was created) are stored in UTC and shown in the user's local time. Calendar dates (check-in, trip day, service dates) have no time zone. API dates and times follow ISO 8601.

---

## 2. Actors and Roles

| Term | Definition |
| --- | --- |
| **Traveler** | A registered end user (leisure or business) who searches, plans, books, pays, and reviews. Has the role `USER`. |
| **Administrator (Admin)** | Agency staff with the `ADMIN` role who manage offerings, slides and users, moderate reviews, and monitor bookings and revenue. Account deletion is subject to the safeguards in Section 5. |
| **Guest** | A visitor who is not logged in. A guest may browse public pages but cannot book, plan trips, or review. |
| **Product Owner** | Deniz Sipahi; decides what the product must contain. |
| **Module owner** | The team member responsible for the backend and frontend of one feature module (D-01 to D-11). |

### Role values

| Value | Meaning |
| --- | --- |
| `USER` | Traveler; can use traveler features and sees only their own data (trips, bookings, reviews). |
| `ADMIN` | Administrator; can use admin endpoints and pages in addition to traveler features. |

---

## 3. Domain Terms

### 3.1 Search and offers

| Term | Definition |
| --- | --- |
| **Public travel API** | The external data source for flights and hotels, used on its free tier. Flights come from Duffel (test mode) and hotels from LiteAPI (Nuitée Connect, sandbox key). Amadeus Self-Service was decommissioned in July 2026 and is not used. |
| **Travel API client** | The single backend client (WBS-2.2) through which all flight and hotel searches go. It uses one provider per domain and is mocked in tests. |
| **Flight provider / Hotel provider** | The interface behind which flight (or hotel) data comes from. Implementations: Duffel for flights, LiteAPI for hotels, and a mock for each. The implementation is chosen with an environment variable (`FLIGHT_PROVIDER=duffel\|mock`, `HOTEL_PROVIDER=liteapi\|mock`). |
| **Mock provider** | A provider that returns seeded sample data instead of calling the external API. Tests and CI always use it. |
| **Offer** | A priced result that the system can show for a flight or a hotel stay. Offer models are shared by the flights and hotels modules. |
| **Flight offer** | A priced flight result with route, airline, times and stops. Bookings retain snapshots; package flights can also store selected offer details as snapshots. |
| **Hotel offer** | An offer for a stay in a hotel in a city for given dates, with the hotel details, a board type, and a price. |
| **Room option** | One bookable room type of a hotel with its own price and the provider's cancellation policy, shown on the hotel detail page. |
| **Segment** | One non-stop leg of a flight, with origin and destination airport (IATA codes), departure and arrival time, carrier, and flight number. |
| **Board type** | The meals included in a hotel rate, for example Room Only, Breakfast Included, or Half Board. |
| **External offer ID** | The ID the travel API gives an offer. It is stored on a booking (`external_offer_id`) but is valid only for a short time. |
| **Offer expiry** | The provider-supplied time at which an offer stops being valid. It can differ between offers. A future flight expiry earlier than the configured booking deadline shortens the pending-payment window. |
| **Local airport time** | A flight time in the time zone of the airport, without a UTC offset, as the travel API returns it. |
| **Sandbox data** | Test data from a provider's test mode (Duffel test mode, LiteAPI sandbox key). Airlines look real, but schedules and prices are not authoritative and the number of results changes between calls. |
| **External rating** | The rating and review count that a travel API supplies for a hotel. It is shown with a clear label and is separate from our own reviews. |
| **Rate limit** | The number of requests a provider allows in a time window (Duffel: 30 per window, probably 60 seconds; LiteAPI sandbox: 5 per second). Exceeding it returns HTTP 429, and the client waits and retries with backoff. |
| **Price comparison** | Showing offers side by side (across airlines or across hotels) so the traveler can compare prices. |
| **Filter / Sort** | Narrowing results (for example by price, rating, amenities) and ordering them (for example cheapest first). |
| **Amenity** | A hotel feature used for filtering, such as Wi-Fi, pool, or breakfast. Amenities come from a seeded reference list of codes (Section 4.6). The hotels module maps the travel API's amenity codes to these codes and ignores codes with no match. |
| **Fallback data** | Sample data served by a mock provider. When a flight or hotel provider reports that it is unavailable, the search service can return sample results marked as fallback data. |
| **Locally managed offering** | An offering (for example a package or an activity) created and stored by an admin in our own database, as opposed to data coming from the travel API. |
| **Hotel record** | A hotel stored in our own database the first time it is booked, reviewed, or used in a package. It is identified by its source (the travel API name or local) and its external ID. Bookings, reviews, and package links refer to the hotel record. |
| **Caching** | Keeping travel API results for a short time (5 to 10 minutes for identical route and date searches) to respect free-tier rate limits and improve response time. |
| **Shown-price memory** | A process-local, 30-minute record of eligible flight and hotel offers returned by the configured provider and shown by that server. Provider-unavailable fallback results are excluded. A matching booking can reuse the recorded price; a restart, expiration or non-match causes a new provider lookup instead. Flight entries are also rejected when their offer expiry has passed. |

### 3.2 Packages

| Term | Definition |
| --- | --- |
| **Package** | A ready-made travel offering for one destination that combines flights, hotels, and activities, created and managed by admins. |
| **Package departure** | A future date and capacity for a package. Remaining seats are calculated from bookings that hold seats; cancelled or expired bookings release them. |
| **Starting option** | A package's dated starting flight, identified by a key, with its own capacity and prices for one and two adults. It can include a return-flight snapshot. The starting country is derived from the origin airport. |
| **Package component cost snapshot** | Admin-only stored flight costs and one- and two-adult hotel quotes used for estimates; the separately entered package selling prices are not automatically replaced. Amounts in different currencies are not converted. |
| **Cover image** | An optional uploaded image or HTTP(S) URL displayed for a package. |
| **Featured package / discount** | Admin-controlled flags and percentage used to highlight a package and show its original and discounted price. |
| **Package day and item** | A day may have a title and text. Ordered flights, hotels and activities describe the package itinerary; hotel and activity entries can have descriptions, images, time and map coordinates. |
| **Saved package** | A traveler-built selection saved per user in the current browser's local storage. It is not a server-synchronized package; associated bookings are separate backend records. |
| **Activity** | A thing to do at a destination (for example a tour or a museum visit). Activities are an admin-managed catalog. They can be part of a package or added to a trip; an itinerary item may also be free text. |
| **Destination** | The city or place a flight, hotel, package, or trip is going to. |

### 3.3 Itinerary

| Term | Definition |
| --- | --- |
| **Trip** | A traveler's own plan for one journey. A trip belongs to exactly one user and is visible only to that user. |
| **Itinerary** | The day-by-day plan of a trip: its days and the items attached to each day. |
| **Day** | One calendar day inside a trip. |
| **Itinerary item** | A flight, a hotel, or an activity attached to a day of a trip. |
| **Print view** | A printable version of the itinerary. |

### 3.4 Booking and payment

| Term | Definition |
| --- | --- |
| **Booking** | A record in our own system that a traveler has reserved a flight, a hotel, or a package. A booking is not a real ticket or room issuance with an airline or hotel (out of scope). |
| **Booking item** | The flight, hotel, or package that a booking refers to. A booking has exactly one booking item (there is no cart). |
| **Booking number** | The unique reference of a booking (at most 20 characters), shown to the traveler and used in emails and receipts. Its format is decided in the booking module. |
| **Price snapshot** | The price (and the key details of the item) copied into the booking at booking time, so that later price changes do not change an existing booking. |
| **Pending-payment deadline** | The time stored on a new unpaid booking. The configured default is one hour for regular and package bookings; a future flight offer expiry can make it earlier. The deadline is not a guarantee that the provider will retain availability. |
| **Booking summary** | The page where the traveler reviews a booking before paying. |
| **My Bookings / Booking history** | The page and list where a traveler sees their own bookings and their statuses. |
| **Cancellation** | An authorized action ending an eligible booking. Traveler cancellation and refund amounts depend on the booking's terms; administrators can cancel open bookings with a full refund of any paid amount. |
| **Payment** | The record of one payment attempt for a booking through the payment gateway. |
| **Payment gateway** | The external service that processes payments: iyzico, used in sandbox/test mode only. |
| **Sandbox / test mode** | The gateway mode in which no real money moves. Live payments are out of scope. |
| **Hosted checkout** | The payment page provided by the gateway. Card details are entered there and are never sent to, stored by, or logged by our servers. |
| **Webhook** | A call from the payment gateway to the backend about a payment. Payment confirmation uses a gateway-verified result, not the browser redirect alone. Refund results are recorded from the gateway response. |
| **Webhook replay** | The gateway sending the same webhook more than once; the backend must handle it without changing the result twice (idempotency). |
| **Receipt** | The proof of a successful payment shown to the traveler and sent by email. |
| **Refund** | Returning an eligible amount through the gateway after cancellation. A flight fare penalty can reduce the amount; some bookings are not cancellable under their terms. |
| **Checkout token** | The token the gateway returns when a hosted checkout is started. A flight and stay paid together can have separate payment rows sharing the token. |
| **Payment transaction ID** | The gateway's ID for the payment item, needed to request a refund. |
| **Fraud status** | The raw fraud-check value returned by the gateway and stored on the payment. Which values allow a payment to become `SUCCEEDED` is decided in the payment module. |

### 3.5 Reviews and ratings

| Term | Definition |
| --- | --- |
| **Review** | A written comment by a traveler about a hotel or a package they booked. |
| **Rating** | A star score (1 to 5) given together with a review. |
| **Average rating** | The mean of the ratings of the published reviews of a hotel or a package, shown on its page. It comes only from our own reviews; external ratings from a travel API are not included. |
| **Completed booking** | A booking with the status `COMPLETED`. Only a user with a completed booking for a hotel or package may review and rate it. |
| **Review moderation** | An admin deleting an inappropriate review. |

### 3.6 Recommendation

| Term | Definition |
| --- | --- |
| **Recommendation** | A suggestion of hotels or packages shown to a user, based on preferences and booking history. |
| **User preferences** | The settings a traveler stores for recommendations: budget level, travel style, preferred cities, and preferred amenities. A traveler may save only some of them. |
| **Budget level** | A traveler's budget on a 1-to-5 scale, relative to our own offers of that type: 1 Budget (cheapest fifth), 2 Economy, 3 Mid-range, 4 Upscale, 5 Luxury (most expensive fifth). It is not a fixed amount of money. |
| **Price level** | The position of a hotel or package on the same 1-to-5 scale, so it can be compared with a budget level. A package's level is computed from its daily price (price per person divided by duration in days) among active packages. A hotel's level is stored; the same rule on the nightly price is suggested. |
| **Travel style** | A traveler's preferred kind of trip, one of five values (Section 4.6). It changes recommendations only through amenity hints. |
| **Content-based filtering** | A recommendation method that compares the features of items with the features the user prefers. |
| **Feature vector** | A list of numbers that describes an item (for example price level, rating, amenities, destination) or a user's preferences. |
| **Cosine similarity** | The measure used to compare two feature vectors; a higher value means a better match. |
| **Fallback recommendation** | A popular or top-rated list shown to a new user who has no history. |
| **Recommended-for-you component** | The frontend component that shows recommendations on hotel and package pages. |

### 3.7 Notifications

| Term | Definition |
| --- | --- |
| **Transactional email** | An email sent because of a user action: registration, password reset, booking confirmation, payment receipt, cancellation, and refund. These are the six email types (see Section 4.6). |
| **Email notification** | The stored record of one email the system sends, with its type, recipient, and delivery status (`QUEUED`, `SENT`, `FAILED`). Emails are sent synchronously, so records are `SENT` or `FAILED`; `QUEUED` is allowed but not used. |
| **Email delivery provider** | The service used to deliver transactional emails; Resend is available through an HTTPS integration. |
| **Mailpit** | A local fake SMTP server used in development and tests to catch emails instead of sending them. |

---

## 4. Status Values

These are the fixed values for the three status groups named in WBS-13.1. Other modules must not invent additional values; a new value needs a decision-log entry and approval of the module owners.

### 4.1 Booking status (`BookingStatus`)

| Value | Meaning | Set by |
| --- | --- | --- |
| `PENDING_PAYMENT` | The booking is created with its price snapshot and waits for payment. | Booking API at creation |
| `CONFIRMED` | The payment succeeded (confirmed by the webhook). The trip is booked and not yet finished. | Payment webhook |
| `COMPLETED` | The booked service date has passed. Reviews are allowed from this status on. | System (scheduled check) |
| `CANCELLED` | An eligible booking was cancelled by the traveler or an administrator. Any refund follows the applicable rules. | Booking API |
| `EXPIRED` | The booking was not paid before its expiry time and is closed without payment. Failed payment attempts alone do not expire a booking. | System (scheduled check) |

Allowed transitions:

```
PENDING_PAYMENT -> CONFIRMED   (payment succeeded)
PENDING_PAYMENT -> CANCELLED   (traveler cancels before paying)
PENDING_PAYMENT -> EXPIRED     (not paid in time)
CONFIRMED       -> CANCELLED   (cancellation with refund)
CONFIRMED       -> COMPLETED   (service date passed)
```

`CANCELLED`, `EXPIRED`, and `COMPLETED` are final; no further transition is allowed. Administrators can cancel or complete eligible bookings, subject to the backend's transition rules.

### 4.2 Payment status (`PaymentStatus`)

| Value | Meaning |
| --- | --- |
| `PENDING` | The checkout was started; the result is not known yet. |
| `SUCCEEDED` | The gateway confirmed the payment by webhook. |
| `FAILED` | The gateway reported that the payment failed or was declined. |
| `REFUND_PENDING` | A refund was requested from the gateway and is not confirmed yet. |
| `REFUNDED` | The gateway confirmed the refund. |
| `REFUND_FAILED` | The gateway rejected the refund or it failed. The money has not been returned. An admin must retry it. |

Allowed transitions:

```
PENDING        -> SUCCEEDED
PENDING        -> FAILED
SUCCEEDED      -> REFUND_PENDING
REFUND_PENDING -> REFUNDED
REFUND_PENDING -> REFUND_FAILED (refund rejected by the gateway; logged)
REFUND_FAILED  -> REFUND_PENDING (admin retries the refund)
```

`FAILED` and `REFUNDED` are final. `REFUND_FAILED` is not final: it stays until an admin retries the refund. The booking stays `CANCELLED` while the refund is retried. A new payment attempt for the same booking creates a new payment record.

### 4.3 Payment and booking relation

| Payment event | Booking status after |
| --- | --- |
| Payment `SUCCEEDED` | `CONFIRMED` |
| Payment `FAILED` | stays `PENDING_PAYMENT` (the traveler may retry until it expires) |
| Payment `REFUNDED` after cancellation | `CANCELLED` |
| Payment `REFUND_FAILED` after cancellation | stays `CANCELLED` (the admin retries the refund) |

### 4.4 Review status (`ReviewStatus`)

| Value | Meaning |
| --- | --- |
| `PUBLISHED` | The review is visible on the hotel or package page and counts in the average rating. |
| `DELETED` | An admin removed the review. It no longer appears on any page and no longer counts in the average rating. |

Allowed transition: `PUBLISHED -> DELETED`. A deleted review is not restored.

### 4.5 Review rules

- A review requires a booking with status `COMPLETED` for that hotel or package.
- One review per user per hotel or package, ever. A deleted review still counts, so the user cannot write a new one for the same hotel or package.
- One review per booking.
- A hotel inside a booked package cannot be reviewed on its own; the review is for the package.
- Rating is a whole number from 1 to 5.

### 4.6 Other fixed values

| Group | Values |
| --- | --- |
| Booking item type | `FLIGHT`, `HOTEL`, `PACKAGE` |
| Itinerary item type | `FLIGHT`, `HOTEL`, `ACTIVITY` |
| Email notification type | `REGISTRATION`, `PASSWORD_RESET`, `BOOKING_CONFIRMATION`, `PAYMENT_RECEIPT`, `CANCELLATION`, `REFUND` |
| Email notification status | `QUEUED`, `SENT`, `FAILED` (`QUEUED` is allowed but not used) |
| Travel style | `RELAX`, `CULTURE`, `ADVENTURE`, `BUSINESS`, `FAMILY` |
| Budget level | `1` to `5` (see Section 3.6) |
| Amenity code | `WIFI`, `PARKING`, `POOL`, `BREAKFAST`, `GYM`, `SPA`, `RESTAURANT`, `AIR_CONDITIONING`, `PET_FRIENDLY`, `AIRPORT_SHUTTLE` |

**Travel style meanings**

| Value | Meaning | Amenity hints used by the recommender |
| --- | --- | --- |
| `RELAX` | Rest and comfort: beach, pool, spa | `SPA`, `POOL` |
| `CULTURE` | Museums, history, city sightseeing | none |
| `ADVENTURE` | Outdoor and active trips | none |
| `BUSINESS` | Work trips | `WIFI`, `AIRPORT_SHUTTLE` |
| `FAMILY` | Travelling with children | `POOL`, `PARKING` |

Hotels and packages have no style column, so a travel style changes rankings only through its amenity hints. `CULTURE` and `ADVENTURE` are stored and shown but do not change rankings.

**Amenity codes** (proposed list; checked against the chosen travel API)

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

---

## 5. Authentication and Security Terms

| Term | Definition |
| --- | --- |
| **Registration** | Creating a user account (first name, last name, email, password; phone number is optional and not used for SMS). A registration email is sent as a notification. There is no email verification: the account is active immediately. |
| **Active / deactivated user** | Every user has an active flag. A deactivated user cannot log in. An admin can deactivate and reactivate accounts, but cannot deactivate their own account. |
| **Account deletion** | An admin may permanently delete a non-admin user only if no booking is pending payment or confirmed. Their trips, authored reviews, email records and reset tokens are removed; finished bookings remain with the user link detached. Admin accounts and the caller's own account cannot be deleted here. |
| **Authentication** | Proving who the user is (login with email and password). |
| **Authorization** | Deciding what an authenticated user may do (by role). |
| **JWT (JSON Web Token)** | The signed token issued at login and sent with each API request to authenticate the user. |
| **Role-based access control (RBAC)** | Restricting endpoints and pages by role (`USER`, `ADMIN`). |
| **Protected endpoint** | An endpoint that refuses unauthenticated requests (401) and wrong-role requests (403). |
| **Password reset** | A flow in which the user receives an email link to set a new password. |
| **Salted hash** | The only form in which passwords are stored. |
| **Development stub user** | A development-only fake user that other modules use until the authentication API (WBS-1.1) is merged. It must not exist in the deployed system. |

---

## 6. Architecture and Technical Terms

| Term | Definition |
| --- | --- |
| **Backend service** | The Spring Boot application that offers the RESTful APIs; one modular service. |
| **Frontend** | The React single-page application (built with Vite) deployed as static files, separately from the backend. |
| **Module** | One feature area (for example Hotels) with its own endpoints, pages, migrations, and tests. Deliverables D-01 to D-11. |
| **REST API** | The HTTP interface of the backend, using JSON. |
| **OpenAPI / Swagger** | The documentation format and page that describes all backend endpoints (generated by springdoc-openapi). |
| **API conventions** | The agreed rules for paths, JSON, errors, IDs, pagination, and roles (WBS-13.4). |
| **ORM** | Object-relational mapping with Spring Data JPA and Hibernate. |
| **ER diagram** | The entity-relationship description of the database; migrations are the implementation source of truth. |
| **Flyway migration** | A versioned SQL script that changes the database schema; named `V<yyyyMMddHHmm>__<module>_<description>.sql`. A migration may change until it is merged into `main`; after that it is never edited and a new one is added. |
| **PostgreSQL** | The relational database; Docker Compose provides a local instance and deployment configures a database separately. |
| **Uploaded image storage** | New pictures are stored in the database table `uploaded_pictures` and served under `/uploads/`. Retention across a redeploy depends on the configured database. |
| **Persistent volume** | Storage that keeps the database data when a container is recreated. |
| **Backup / Restore** | Copying database data and restoring it to a clean database. A scheduled backup and successful restore remain to be verified. |
| **Docker Compose** | A local development tool for PostgreSQL and Mailpit, with an optional full-stack backend profile. |
| **CI (Continuous Integration)** | GitHub Actions workflow that runs tests on every pull request. |
| **CD (Continuous Deployment)** | The pipeline that deploys a service after a merge. Frontend and backend have separate pipelines. |
| **Cloud deployment** | Separately hosted frontend and backend services with a separately configured database. The checked-in backend deployment configuration targets Render. |
| **Pull request (PR)** | A proposed change in GitHub that another member reviews before merging. |
| **Decision log** | The record of team decisions, including any change to shared contracts. |
| **Optimistic locking** | A version number on a booking so that the payment webhook, a cancellation, and the expiry job cannot overwrite each other's change. |
| **Environment variable** | A setting read from the environment, never committed to Git. Used to choose the provider implementations and to hold secrets such as `DUFFEL_ACCESS_TOKEN` and `LITEAPI_KEY`. |

---

## 7. Project Management Terms

| Term | Definition |
| --- | --- |
| **Epic** | A major feature area in the charter (Epic 1 to Epic 11). |
| **Task (T-xx)** | A functional requirement or work area in Section 1.3 of the Project Plan (T-01 to T-15). |
| **Deliverable (D-xx)** | A product of the project in Section 1.2 of the Project Plan (D-01 to D-15). |
| **WBS activity (WBS-x.y)** | A sized piece of work under a task, with an owner, dates, and a completion condition. |
| **Size (T/S/M/L/XL)** | Tiny, Small, Medium, Large, Extra-large; converted to man-weeks (0.10, 0.25, 0.50, 1.00, 2.00). |
| **Man-week** | 40 person-hours of work. |
| **FTE** | Full-time equivalent; each member gives 0.25 FTE (about 10 hours per week). |
| **AI factor** | The assumed 20% effort reduction (×0.8) on coding, testing, and documentation activities because of AI assistants used as support tools. |
| **PERT chart** | The network diagram of activities and their dependencies. |
| **Critical path** | The chain of activities with zero float; any delay in it delays the project. |
| **Float** | The number of days an activity can be late without delaying the project. |
| **Milestone** | A zero-duration point in the schedule (for example M1: WBS-13.2 and WBS-10.1 done). |
| **Gantt chart** | The timeline chart of all activities and course deadlines. |
| **Risk (R-xx)** | A possible problem with a probability, an impact, and a mitigation plan. |
| **Test-first** | Writing the tests before the implementation; each member does this for their own modules. |
| **Definition of done (module)** | Endpoints documented in Swagger, backend and frontend tests passing in CI, and pages working in a browser against the deployed backend. |
| **Requirement Specification Report** | Course report with the requirements and user stories (due 02.11.2026). |
| **Requirement Analysis Report** | Course report with use cases and analysis models (due 23.11.2026). |
| **Software Design Report** | Course report with architecture, class, sequence, and ER diagrams (due 07.12.2026). |
| **Software Test Report** | Course report with test cases and results (due 21.12.2026). |

---

## 8. Out-of-Scope Terms (Do Not Use as Requirements)

The following are explicitly out of scope (charter Section 3). Do not write requirements, user stories, or tests for them.

- Chatbot or conversational assistant
- Live payments with real money
- Real ticket or room issuance
- Native mobile apps and app store publishing
- Microservice-per-feature architecture and Kubernetes
- Database replication and high availability
- SMS and push notifications
- Multi-language support and multi-currency conversion
- Cookie-based tracking, cookie consent banners, and cookie policy
- Visa, insurance, and loyalty program features

---

## 9. Requirement Template (shared by all members)

Each member writes the requirements of their module in this form for the Requirement Specification Report.

**User story**

> As a *[Traveler | Administrator]*, I want to *[action]* so that *[benefit]*.

**Acceptance criteria**

- Given *[context]*, when *[action]*, then *[expected result]*.
- Given *[context]*, when *[action]*, then *[expected result]*.

**Fields to fill in**

| Field | Content |
| --- | --- |
| ID | Module prefix and number (for example `PKG-01`) |
| Title | Short name |
| Module / Deliverable | For example Travel packages module / D-04 |
| WBS activity | For example WBS-4.1 |
| Role | `USER` or `ADMIN` |
| Priority | Must (all features in the charter are committed; there are no stretch goals) |
| Related statuses | Status values from Section 4, if any |
| Notes | Dependencies, API paths, risks |

---

## 10. Changing This Glossary

1. Propose the change in a pull request that edits latest glossary md file.
2. Changes to status values or role values need approval from the owners of the affected modules (booking, payment, reviews, admin, email) and an entry in the decision log.
3. Do not rename existing values; add a Flyway migration and keep a short compatibility period if a value must change (see risk R-06 and R-07).
