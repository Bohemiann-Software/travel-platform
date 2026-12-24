# Software Engineering — Requirements Analysis

## Cover Page

| Field | Details |
|---|---|
| **Course** | BLG 411E Software Engineering |
| **Report name** | Requirements Analysis |
| **Project title** | Shahrud |
| **Group name / number** | Bohemian Software |
| **Group members** | Murat Toprak — 150230010, Mehmet Berkay Balcı — 150230090, İnci Ganbarlı — 912600268, Cumali Sarı — 150230038, Anıl Tevek — 110190202, Deniz Sipahi — 150230006 |
| **Instructor** | Tolga Ovatman |
| **Submission date** | 2026-11-26 |
| **Document version** | 1.3 |

---

## Change Log


| Version | Date | Author(s) | Section(s) affected | Change type | Description of change |
|---|---|---|---|---|---|
| 1.0 | 2026-11-26 | Cumali Sarı | All | Added | Document created from the Requirements Specification v1.0 (2026-11-06) and v1.1 (2026-11-16), which used Charter v1.1, Project Plan v1.1 and Glossary v1.1. Plan v1.1 replaced the 8 deliverables of v1.0 by 15 module deliverables (D-01 to D-15) and remapped the tasks; this report uses the v1.1 IDs. |
| 1.0 | 2026-11-26 | Cumali Sarı | 4, 5 | Added | User Interface Model (10 screens) and Flow Diagrams (ER diagram, data considerations, DFD levels 0 to 2). |
| 1.0 | 2026-11-26 | Cumali Sarı | All | Updated | Text shortened to the 7500-word limit; related requirements merged (62 to 58) and renumbered; use cases and user stories shortened. |
| 1.0 | 2026-11-26 | Cumali Sarı | 2.1, 3.4 | Updated | Glossary v1.2 and ER v1.3: user deactivation (FR-33); first and last name (FR-01); booking number, traveler count (FR-20); synchronous email (FR-50); travel style values (FR-38); external rating labelled (FR-53). |
| 1.0 | 2026-11-26 | Cumali Sarı | 2.1, 2.2, 3.4 | Updated | Travel API Research v1.0: Duffel (flights) and LiteAPI (hotels) replace Amadeus; mock fallback (FR-13); offer expiry (UC-10); rate limit, currency, time rules (NFR-06, NFR-14). |
| 1.1 | 2026-12-20 | Project team | 1, 2, 3, 4, 5 | Updated | Shahrud name, package and itinerary changes, user deletion safeguards, current data model and deployment limitations. Original requirement IDs and historical diagrams are retained. |
| 1.2 | 2026-12-24 | Project team | 2, 3, 4, 5 | Updated | Starting flights and prices, booking actions, cancellation policy, shared checkout and database-backed pictures. Historical illustrations remain identified as such. |
| 1.3 | 2026-12-24 | Project team | 2, 3, 5 | Updated | Booking shown-price reuse, provider repricing and payment deadlines, based on `main` at `6d14962`. |

---

## 1. Introduction

Shahrud is a travel platform where **travelers** search flights and hotels, browse packages, plan trips, book and pay in sandbox mode, receive emails and write eligible reviews. **Administrators** manage packages, activities, landing slides and users, moderate reviews, and monitor bookings and revenue. A content-based recommender suggests hotels and packages. The system uses a Spring Boot backend, PostgreSQL and a separately deployed React frontend.

This document states what the system shall do (Section 2), who uses it and how (Section 3), how screens look (Section 4), and how data is stored and flows (Section 5). It is based on Charter v1.3, Project Plan v1.3, Glossary v1.4, ER Diagram v1.5 and Travel API Research v1.0. Plan v1.1 remains the source of the original task and deliverable IDs. The requirements are targets, not proof of implementation or acceptance.

---

## 2. System Requirements

### 2.1 Functional Requirements

Each requirement names its task and deliverable (Project Plan v1.1). A module is also accepted only if its endpoints are in OpenAPI, its tests pass in CI and its pages work against the deployed backend.

| ID | Task | Deliv. | Functional requirement | Priority | Verification |
|---|---|---|---|---|---|
| FR-01 | T-01 | D-01, D-13 | The system shall create a `USER` account when a guest gives a unique email, a valid password, and first and last name. | Must | Duplicate or invalid input rejected. |
| FR-02 | T-01 | D-01 | The system shall log in a user by email and password with a JWT, and refuse deactivated accounts. | Must | Wrong password and deactivated user get 401. |
| FR-03 | T-01 | D-01 | The system shall end the session on logout. | Must | Protected pages redirect to login. |
| FR-04 | T-01 | D-01 | The system shall email a single-use reset link and let the user set a new password through it. | Must | Used or expired link rejected. |
| FR-05 | T-01 | D-01 | The system shall let a user view and edit their own profile. | Must | Edits persist; other profiles unreachable. |
| FR-06 | T-01 | D-01 | The system shall refuse unauthenticated (401) and wrong-role (403) requests and show a `USER` only own trips, bookings and reviews. | Must | Tests for 401, 403 and data isolation. |
| FR-07 | T-02 | D-02 | The system shall search flights by origin, destination and date through the travel API client. | Must | Offers returned (client mocked). |
| FR-08 | T-02 | D-02 | The system shall filter flights (airline, price, departure time) and sort them (price, duration, departure). | Must | Lists match criteria. |
| FR-09 | T-02 | D-02 | The system shall compare airline prices side by side and show flight details with segments and currency. | Must | Comparison and detail pages show data. |
| FR-10 | T-03 | D-03 | The system shall search hotels by city and dates through the travel API client. | Must | Hotels returned for city and dates. |
| FR-11 | T-03 | D-03 | The system shall filter hotels by price, rating and amenities and sort them. | Must | Results match all filters. |
| FR-12 | T-03 | D-03 | The system shall compare hotel prices and show hotel details with room options, board type and cancellation policy. | Must | Detail page lists room options. |
| FR-13 | T-02, T-03 | D-02, D-03 | The system shall show a clear message and sample (mock) data when a travel provider fails or is rate-limited. | Must | Test with failing client. |
| FR-14 | T-04 | D-04 | The system shall let visitors browse packages and choose a dated starting option with its flight, available seats and party price. | Must | Search finds matching packages; selected option determines the price. |
| FR-15 | T-04 | D-04, D-13 | The system shall let an `ADMIN` manage packages, starting and return flights, capacity, occupancy prices and private component cost snapshots. | Must | Non-admin writes and component cost access are refused. |
| FR-16 | T-05 | D-05, D-13 | The system shall let a user create, edit and delete a trip with name, destination and dates, and create its days. | Must | Trip and days listed. |
| FR-17 | T-05 | D-05 | The system shall let a user attach, reorder and remove items (`FLIGHT`, `HOTEL`, `ACTIVITY`, free text) on a day. | Must | Items shown in chosen order. |
| FR-18 | T-05 | D-05 | The system shall show the day-by-day plan only to the trip owner. | Must | Other user refused. |
| FR-19 | T-05 | D-05 | The system shall provide a print view of the itinerary. | Must | Print view shows all days. |
| FR-20 | T-06 | D-06, D-13 | The system shall create a booking for one item (`FLIGHT`, `HOTEL` or `PACKAGE`) with price snapshot, booking number, traveler count and status `PENDING_PAYMENT`. | Must | Later price changes do not affect it. |
| FR-21 | T-06 | D-06 | The system shall show a booking summary before payment. | Must | Summary shows item, price, status. |
| FR-22 | T-06 | D-06 | The system shall allow only these status changes: `PENDING_PAYMENT` to `CONFIRMED`, `CANCELLED` or `EXPIRED`; `CONFIRMED` to `CANCELLED` or `COMPLETED`. | Must | Transition unit tests. |
| FR-23 | T-06 | D-06 | The system shall set `EXPIRED` on unpaid bookings after their expiry time and `COMPLETED` on confirmed bookings after the service date, by a scheduled check. | Must | Test with fixed dates. |
| FR-24 | T-06 | D-06 | The system shall list a user's own bookings with statuses. | Must | Only own bookings listed. |
| FR-25 | T-06 | D-06 | The system shall allow travelers and admins to cancel eligible bookings under the applicable rules. | Must | Final-state and policy-disallowed cancellations are refused. |
| FR-26 | T-07 | D-07 | The system shall start a sandbox payment through the gateway's hosted checkout as `PENDING`; card data never reaches our servers. | Must | No card data in requests or logs. |
| FR-27 | T-07 | D-07 | The system shall verify the gateway payment result: success gives `SUCCEEDED` and `CONFIRMED`; failure gives `FAILED` and the booking stays `PENDING_PAYMENT`. | Must | Sandbox payment confirms booking after gateway verification. |
| FR-28 | T-07 | D-07 | The system shall ignore a repeated webhook. | Must | Replay test. |
| FR-29 | T-07 | D-07 | The system shall show a receipt after successful payment. | Must | Receipt shows amount and date. |
| FR-30 | T-07 | D-07 | The system shall request the eligible refund when a paid booking is cancelled: `REFUND_PENDING`, then `REFUNDED` or `REFUND_FAILED`. | Must | Sandbox refund test, including applicable fare penalties. |
| FR-31 | T-07, T-08 | D-07, D-08 | The system shall let an `ADMIN` retry a `REFUND_FAILED` payment. | Must | Retry sends new refund request. |
| FR-32 | T-08 | D-08 | The system shall allow only an `ADMIN` to use admin pages and endpoints. | Must | Others refused. |
| FR-33 | T-08 | D-08 | The system shall let an `ADMIN` search users, deactivate or reactivate accounts, and permanently delete eligible non-admin users. | Must | Deactivated users cannot log in; deletion safeguards and booking retention are enforced. |
| FR-34 | T-08 | D-08 | The system shall let an `ADMIN` search bookings and cancel or complete eligible bookings. | Must | Search and actions follow authorization and state rules. |
| FR-35 | T-08 | D-08 | The system shall let an `ADMIN` add, edit and delete activities (the activity catalog). | Must | Changes appear in packages and trips. |
| FR-36 | T-08, T-12 | D-08, D-11 | The system shall let an `ADMIN` delete a review (`PUBLISHED` to `DELETED`), which then leaves pages and averages. | Must | Review and average updated. |
| FR-37 | T-08 | D-08 | The system shall show an `ADMIN` charts of users, bookings and revenue. | Must | Values equal database counts. |
| FR-38 | T-09 | D-09 | The system shall store preferences: budget level 1 to 5, travel style (`RELAX`, `CULTURE`, `ADVENTURE`, `BUSINESS`, `FAMILY`), cities and amenities. | Must | Invalid values rejected. |
| FR-39 | T-09 | D-09 | The system shall rank hotels and packages by cosine similarity between item vectors and the user's preference and history vector. | Must | Fixed data gives expected ranking. |
| FR-40 | T-09 | D-09 | The system shall show popular or top-rated items to users without history. | Must | New user sees fallback. |
| FR-41 | T-09 | D-09 | The system shall show a recommended-for-you component on hotel and package pages. | Must | Component visible. |
| FR-42 | T-10 | D-14, D-15 | The system shall publish OpenAPI documentation of all endpoints and a health endpoint. | Must | Swagger lists all endpoints. |
| FR-43 | T-10 | D-14 | The system shall support starting backend, PostgreSQL and Mailpit with the Docker Compose full-stack profile. | Must | Runs from README. |
| FR-44 | T-10 | D-14 | The system shall deploy backend and frontend separately, with persistent database storage. | Must | Separate deployments; database data survives. |
| FR-45 | T-10 | D-14 | The system shall run separate CI workflows for backend and frontend on every pull request. | Must | Both green on main. |
| FR-46 | T-10 | D-14 | The system shall back up the database on a schedule, restorable on a clean database. | Must | One restore recorded. |
| FR-47 | T-11 | D-10 | The system shall send `REGISTRATION` and `PASSWORD_RESET` emails. | Must | Arrive in Mailpit. |
| FR-48 | T-11 | D-10 | The system shall send `BOOKING_CONFIRMATION` and `PAYMENT_RECEIPT` emails when a booking is confirmed. | Must | Sent after sandbox payment. |
| FR-49 | T-11 | D-10 | The system shall send `CANCELLATION` and `REFUND` emails. | Must | Sent after cancel and refund. |
| FR-50 | T-11 | D-10 | The system shall send emails synchronously and record each with type, recipient and status `SENT` or `FAILED`; a mail failure never fails the user's action. | Must | Failure test. |
| FR-51 | T-12 | D-11 | The system shall let a user review and rate (1 to 5) a hotel or package only with a `COMPLETED` booking for it. | Must | Review without booking refused. |
| FR-52 | T-12 | D-11 | The system shall allow one review per user per hotel or package (also after deletion) and per booking; a hotel inside a package is reviewed through the package. | Must | Second review refused. |
| FR-53 | T-12 | D-11 | The system shall show published reviews and the average of our own ratings on hotel and package pages, with a travel API rating labelled separately. | Must | Average equals mean of `PUBLISHED`. |
| FR-54 | T-13 | D-12 | The system shall provide a responsive frontend shell (layout, navigation, theme, shared components, protected routes). | Must | Walkthrough on desktop and phone. |
| FR-55 | T-13 | D-13 | The PostgreSQL schema shall be built from Flyway migrations and documented in the current ER model. | Must | Clean PostgreSQL build from migrations. |
| FR-56 | T-13 | D-15 | The system shall follow the API conventions (paths, JSON, errors, pagination, roles). | Must | Convention review. |
| FR-57 | T-14 | D-15 | The project shall provide README, OpenAPI file, glossary, diagrams and decision log so that a new member can run the system. | Must | Run from README alone. |
| FR-58 | T-15 | D-01 to D-11, D-14, D-15 | The system shall allow all traveler and admin flows end to end on the cloud deployment. | Must | Integration run and demo. |

**Notes:** one booking has one item (no cart). A browser callback or an authenticated webhook triggers verification of the gateway payment result. Admin statistics, average rating and recommendations are computed, not stored.

**Implementation update:** FR-14–15 includes starting options with individual flight, date, capacity, one- and two-adult prices and optional return flight; the departure's country comes from its origin airport. Admins can save flight costs and hotel quotes for one and two adults as private cost snapshots, without changing selling prices or converting currencies. A package party has one or two adults and up to 15 children, charged at the selected adult price per person. FR-16–18 includes server-stored trips; traveler-built saved packages are browser-local, while bookable parts create separate bookings. A flight and stay may share a checkout. Under FR-33, an admin cannot delete an admin account or a user with pending-payment or confirmed bookings. New uploaded pictures use the database; database persistence and backup/restore remain deployment concerns.

**Booking update (`6d14962`):** The server retains eligible flight and hotel offers returned by the configured provider and shown to users in process memory for up to 30 minutes; provider-unavailable fallback results are excluded. At booking, it uses a matching entry if available; otherwise it obtains a current provider offer and stores its price, which may differ from the earlier display. Currency must match. The default pending-payment window is one hour, including packages; an earlier future flight-offer expiry shortens it. These windows are configurable, the memory is lost on restart, and provider availability is not guaranteed.

### 2.2 Non-functional Requirements

Values come from Project Plan Section 1.4 and the glossary; no other thresholds were invented.

| ID | Quality | Non-functional requirement | Applies to | Measurement |
|---|---|---|---|---|
| NFR-01 | Security | Passwords shall be stored only as salted hashes. | FR-01, FR-04 | Table review, log check. |
| NFR-02 | Security | JWT and role shall be checked on every protected endpoint, `ADMIN` on every admin endpoint. | FR-06, FR-32 | Access tests. |
| NFR-03 | Security | Card data shall never be stored or logged. | FR-26 | Request and log inspection. |
| NFR-04 | Security | No secrets in Git, database port not public, HTTPS on public URLs. | Whole system | PR checklist, port check. |
| NFR-05 | Performance | Search and list pages shall respond within 2 seconds for typical queries at about 20 concurrent users. | FR-07, FR-10, FR-14, FR-24 | Load script on deployment. |
| NFR-06 | Performance | Identical searches shall be cached 5 to 10 minutes; on HTTP 429 the client backs off (Duffel 30 per window, LiteAPI sandbox 5 per second). | FR-07, FR-10 | Cache and 429 tests. |
| NFR-07 | Usability | The frontend shall be responsive, consistent, with clear error and empty states and few steps to book. | FR-54 | Walkthrough, three outside testers. |
| NFR-08 | Reliability | The system shall keep working with mock data when a travel provider fails. | FR-13 | Failing-client test. |
| NFR-09 | Reliability | Booking and payment statuses shall stay consistent, also on replayed webhooks. | FR-22, FR-27, FR-28 | Transition and replay tests. |
| NFR-10 | Reliability | The database shall be backed up daily with a tested restore. | FR-46 | Restore in test report. |
| NFR-11 | Maintainability | Code shall be modular, test-first, reviewed by another module's member, and tested in CI. | Whole system | CI and review history. |
| NFR-12 | Deployability | Frontend and backend deploy independently; configuration through environment variables. | FR-44 | Separate deployments. |
| NFR-13 | Privacy | No cookie tracking or banner; only data needed for accounts, bookings and reviews is stored. | Whole system | Review against ER diagram. |
| NFR-14 | Data | Dates and times follow ISO 8601; instants are UTC, calendar dates have no zone, flight times are local airport time; money is amount plus currency code, shown in the currency the provider returned (no conversion). | Whole system | API tests. |

**Assumptions:** "demo load" means about 20 concurrent users. Offers retain their provider currency; package currency must match the configured system currency. No currency conversion is implied.

---

## 3. Use Cases

### 3.1 User Types

| ID | User type | Description and responsibilities | Goals / typical actions | Requirements |
|---|---|---|---|---|
| UT-01 | Guest | Visitor not logged in. | Browse flights, hotels, packages; register; log in. | FR-01 to FR-04, FR-07 to FR-14 |
| UT-02 | Traveler (`USER`) | Registered user; sees only own data. | Plan, book, pay, cancel, review. | FR-05 to FR-30, FR-38 to FR-41, FR-51 to FR-53 |
| UT-03 | Administrator (`ADMIN`) | Agency staff with traveler features plus admin pages. | Manage offers and users, moderate, retry refunds. | FR-15, FR-31 to FR-37 |
| UT-04 | Travel APIs (external) | Duffel (flights), LiteAPI (hotels). | Return offers; may fail or throttle. | FR-07, FR-10, FR-13 |
| UT-05 | Payment gateway (external) | iyzico sandbox. | Process payments and refunds; call webhook. | FR-26 to FR-31 |
| UT-06 | Email provider (external) | Delivers emails; Mailpit in tests. | Deliver emails. | FR-47 to FR-50 |
| UT-07 | Scheduler (system) | Time-based checks. | Expire and complete bookings; back up. | FR-23, FR-46 |
| UT-08 | Team member | Developer or operator. | Run, deploy, verify the release. | FR-42 to FR-46, FR-57, FR-58 |

**Role distinctions:** guests browse only; a `USER` cannot use admin endpoints; an `ADMIN` can manage eligible bookings. External systems and the scheduler do not log in.

### 3.2 User Scenarios

#### Personas

| ID | Persona | User type | Goals and context | Needs or constraints |
|---|---|---|---|---|
| P-01 | Elif Demir | UT-02 | Leisure traveler planning city trips with friends. | Uses phone and laptop; wants one place. |
| P-02 | Kerem Aksoy | UT-02 | Business traveler comparing flights. | Needs speed and receipts. |
| P-03 | Selin Yıldız | UT-03 | Agency staff managing offers and users. | Needs overview and control. |
| P-04 | Berk Kaya | UT-08 | Team member deploying the platform. | Needs repeatable setup. |

#### Scenario Narratives

**SC-01 — Account and login.** P-01. **Related requirements:** FR-01, FR-02, FR-03, FR-05, FR-06, FR-47.  
Elif registers, receives a registration email, logs in, edits her profile and logs out.

**SC-02 — Password reset.** P-01. **Related requirements:** FR-04, FR-47.  
Elif forgot her password, requests a reset email, opens the link and sets a new password.

**SC-03 — Comparing flights.** P-02. **Related requirements:** FR-07, FR-08, FR-09, FR-13.  
Kerem searches Istanbul to London, filters, sorts by price and compares offers. If the provider fails, sample data appears.

**SC-04 — Finding a hotel.** P-01. **Related requirements:** FR-10, FR-11, FR-12, FR-13, FR-41, FR-53.  
Elif searches and filters Istanbul hotels and opens one with rooms, ratings and recommendations.

**SC-05 — Browsing packages.** P-01. **Related requirements:** FR-14, FR-53.  
Elif searches packages for Rome and opens one to see its parts, price and rating.

**SC-06 — Managing offers.** P-03. **Related requirements:** FR-15, FR-32, FR-35.  
Selin adds an activity, searches for a hotel, creates a package with departure dates and a cover image, edits its price and deactivates an old package.

**SC-07 — Planning an itinerary.** P-01. **Related requirements:** FR-16, FR-17, FR-18, FR-19.  
Elif creates a trip, adds a flight, a hotel and activities to days, reorders them and prints the plan.

**SC-08 — Booking and paying.** P-02. **Related requirements:** FR-20, FR-21, FR-22, FR-23, FR-24, FR-26, FR-27, FR-28, FR-29, FR-48, FR-50.  
Kerem books a flight and pays at the hosted checkout. A browser callback or authenticated webhook triggers verification; repeated notifications do not settle it twice. A receipt and emails follow. An unpaid booking would expire.

**SC-09 — Cancelling a paid booking.** P-02 and P-03. **Related requirements:** FR-22, FR-25, FR-30, FR-31, FR-49.  
Kerem cancels a confirmed booking and gets a cancellation email. If the refund fails, Selin retries it and a refund email follows.

**SC-10 — Monitoring and moderating.** P-03. **Related requirements:** FR-32, FR-33, FR-34, FR-36, FR-37.  
Selin reads statistics, searches users, lists bookings, deactivates a user and deletes a review. She may delete an eligible non-admin user subject to the booking safeguards.

**SC-11 — Recommendations.** P-01. **Related requirements:** FR-38, FR-39, FR-40, FR-41.  
Elif stores preferences and sees ranked recommendations; a new user sees popular items.

**SC-12 — Reviewing a trip.** P-01. **Related requirements:** FR-22, FR-23, FR-51, FR-52, FR-53.  
After the service date a check completes Elif's booking; she reviews the hotel once and the average updates.

**SC-13 — Running and releasing.** P-04. **Related requirements:** FR-42 to FR-46, FR-54 to FR-58.  
Berk starts the system from the README, merges a pull request, deploys both services separately and restores a backup.

#### User Stories Linked to the Project Plan


| ID | Scenario | WBS | User story | Requirements |
|---|---|---|---|---|
| US-01 | SC-01, SC-02 | WBS-1.1 | As a user, I want to register, log in and reset my password. | FR-01 to FR-06 |
| US-02 | SC-01, SC-02 | WBS-1.2 | As a traveler, I want account pages to manage my profile. | FR-01 to FR-05 |
| US-03 | SC-03 | WBS-2.3 | As a traveler, I want to search, filter and compare flights. | FR-07 to FR-09 |
| US-04 | SC-03 | WBS-2.4 | As a traveler, I want flight pages with filters and details. | FR-08, FR-09 |
| US-05 | SC-04 | WBS-3.1 | As a traveler, I want to search and compare hotels so that I find a suitable one. | FR-10 to FR-12 |
| US-06 | SC-04 | WBS-3.2 | As a traveler, I want hotel pages with room options. | FR-11, FR-12 |
| US-07 | SC-05, SC-06 | WBS-4.1 | As a traveler I want to search packages; as an admin I want to manage them. | FR-14, FR-15 |
| US-08 | SC-05 | WBS-4.2 | As a traveler, I want package pages to compare trips. | FR-14 |
| US-09 | SC-07 | WBS-5.1 | As a traveler, I want trips, days and items saved privately. | FR-16 to FR-18 |
| US-10 | SC-07 | WBS-5.2 | As a traveler, I want a planner and print view. | FR-17 to FR-19 |
| US-11 | SC-08, SC-09, SC-12 | WBS-6.1 | As a traveler, I want bookings with a fixed price and clear statuses, and to cancel them. | FR-20, FR-22, FR-23, FR-25 |
| US-12 | SC-08, SC-09 | WBS-6.2 | As a traveler, I want summary, My Bookings and cancel pages. | FR-21, FR-24, FR-25 |
| US-13 | SC-08, SC-09 | WBS-7.2 | As a traveler, I want to pay safely, get a receipt and a refund. | FR-26 to FR-30 |
| US-14 | SC-06, SC-09, SC-10 | WBS-8.1 | As an admin, I want admin endpoints for users, bookings, reviews, refunds and statistics. | FR-31 to FR-34, FR-36, FR-37 |
| US-15 | SC-06, SC-10 | WBS-8.2 | As an admin, I want dashboard pages for offers, users, bookings and charts. | FR-15, FR-32 to FR-35, FR-37 |
| US-16 | SC-04, SC-11 | WBS-9.1 | As a traveler, I want recommendations so that I find suitable options faster. | FR-38 to FR-41 |
| US-17 | SC-13 | WBS-10.1 to 10.4 | As a team member, I want local setup, CI, separate deployment and backups. | FR-42 to FR-46 |
| US-18 | SC-01, SC-02, SC-08, SC-09 | WBS-11.1 | As a traveler, I want emails for account, booking, payment and refund events. | FR-47 to FR-50 |
| US-19 | SC-10, SC-12 | WBS-12.1 | As a traveler with a completed booking I want to review; as an admin I want to delete reviews. | FR-36, FR-51, FR-52 |
| US-20 | SC-04, SC-05, SC-12 | WBS-12.2 | As a traveler, I want review pages with average ratings. | FR-51 to FR-53 |
| US-21 | SC-13 | WBS-13.5, 13.6 | As a traveler, I want one consistent layout so that the site is easy to use. | FR-54 |
| US-22 | SC-13 | WBS-15.1, 15.2 | As a team member, I want end-to-end integration and a rehearsed demo. | FR-58 |
| US-23 | — | WBS-2.1, 2.2, 7.1, 13.1 to 13.4, 14.1 to 14.4 | No user story: internal activities (research, shared client, glossary, ER, conventions, coordination, reports) that support FR-07, FR-10, FR-13, FR-26, FR-27, FR-55 to FR-57. | — |

### 3.3 Use Case Diagrams

Seven UML diagrams show actors (left: users; right: external systems), the system boundary, use cases, and «include» and «extend» relations. A traveler also does everything a guest does.

#### 3.3.1 Whole-System Use Case Diagram

![3.3.1 Whole-System Use Case Diagram](images/uc_diagram_1.png)

All 15 tasks have a use case. UC-19 is included by payment and cancellation (and by registration and password reset, 3.3.2); payment includes booking creation.

#### 3.3.2 Accounts and authentication

![3.3.2 Accounts and authentication](images/uc_diagram_2.png)

Covers T-01 (FR-01 to FR-06, UC-01 to UC-04). Registration and password reset include the email use case.

#### 3.3.3 Search, packages and recommendations

![3.3.3 Search, packages and recommendations](images/uc_diagram_3.png)

Covers T-02, T-03, T-04 (browsing), T-09 (UC-05 to UC-07, UC-17). Recommendations extend the hotel and package pages.

#### 3.3.4 Itinerary planner

![3.3.4 Itinerary planner](images/uc_diagram_4.png)

Covers T-05 (UC-09). Printing is optional, so it extends planning.

#### 3.3.5 Booking, payment and email

![3.3.5 Booking, payment and email](images/uc_diagram_5.png)

Covers T-06, T-07, T-11 (UC-10 to UC-14, UC-19, UC-20). Payment includes booking creation and email.

#### 3.3.6 Administration and reviews

![3.3.6 Administration and reviews](images/uc_diagram_6.png)

Covers T-04 (admin), T-08, T-12 (UC-08, UC-15, UC-16, UC-18).

#### 3.3.7 Platform, deployment and release

![3.3.7 Platform, deployment and release](images/uc_diagram_7.png)

Covers T-10, T-13, T-14, T-15 (UC-21 to UC-23).

### 3.4 Use Cases

#### 3.4.1 Use Case Coverage Matrix

| Task | Functional requirements | Use cases | Scenarios |
|---|---|---|---|
| T-01 Accounts | FR-01 to FR-06 | UC-01 to UC-04 | SC-01, SC-02 |
| T-02 Flights | FR-07 to FR-09, FR-13 | UC-05 | SC-03, SC-04 |
| T-03 Hotels | FR-10 to FR-13 | UC-06 | SC-03, SC-04 |
| T-04 Packages | FR-14, FR-15 | UC-07, UC-08 | SC-05, SC-06 |
| T-05 Itinerary | FR-16 to FR-19 | UC-09 | SC-07 |
| T-06 Booking | FR-20 to FR-25 | UC-10, UC-12, UC-13, UC-20 | SC-08, SC-09, SC-12 |
| T-07 Payment | FR-26 to FR-31 | UC-11, UC-13, UC-14 | SC-08, SC-09 |
| T-08 Admin | FR-31 to FR-37 | UC-08, UC-14, UC-15, UC-16 | SC-06, SC-09, SC-10 |
| T-09 Recommendation | FR-38 to FR-41 | UC-17 | SC-04, SC-11 |
| T-10 Platform | FR-42 to FR-46 | UC-21 | SC-13 |
| T-11 Email | FR-47 to FR-50 | UC-19 (also UC-01, 03, 11, 13) | SC-01, SC-02, SC-08, SC-09 |
| T-12 Reviews | FR-36, FR-51 to FR-53 | UC-16, UC-18 | SC-04, SC-05, SC-10, SC-12 |
| T-13 Foundation | FR-54 to FR-56 | UC-22, UC-23 | SC-13 |
| T-14 Documentation | FR-57 | UC-23 | SC-13 |
| T-15 Integration | FR-58 | UC-23 | SC-13 |

A = alternative flow, E = error flow.

#### UC-01 — Register account
**Actors:** UT-01, UT-06. **Task / FR:** T-01 / FR-01, FR-47. **Pre:** guest not logged in.  
**Main:** 1. Guest enters email, password, first and last name. 2. System validates, creates a `USER` account and stores the password hashed. 3. System sends the `REGISTRATION` email (UC-19) and logs the guest in.  
**A1** (step 1): guest already registered, continues with UC-02. **E1** (step 2): invalid input or email in use, errors shown, no account. **E2** (step 3): email fails, account stays.  
**Post:** account exists.

#### UC-02 — Log in and log out
**Actors:** UT-01. **Task / FR:** T-01 / FR-02, FR-03, FR-06. **Pre:** account exists.  
**Main:** 1. User enters email and password. 2. System verifies and issues a JWT. 3. User works with role-based pages, then logs out. 4. System ends the session.  
**A1:** protected page without login redirects to login and returns after success. **E1** (step 2): wrong credentials or deactivated account, 401, no token. **E2:** token expired, redirect to login. **E3:** `USER` opens admin page, 403.  
**Post:** token valid until logout.

#### UC-03 — Reset password
**Actors:** UT-01, UT-06. **Task / FR:** T-01 / FR-04, FR-47. **Pre:** account exists.  
**Main:** 1. User enters email. 2. System sends a `PASSWORD_RESET` email (UC-19). 3. User opens the link and enters a new password. 4. System stores the new hash.  
**A1** (step 2): unknown email shows the same confirmation, no email. **E1** (step 4): link used or expired, request a new one. **E2:** weak password, asked again.  
**Post:** new password works.

#### UC-04 — Manage profile
**Actors:** UT-02. **Task / FR:** T-01 / FR-05. **Pre:** logged in.  
**Main:** 1. User opens the profile. 2. System shows own data. 3. User edits and saves. 4. System validates and stores.  
**A1:** user discards changes. **E1:** invalid input, old data kept. **E2:** session expired, login first.  
**Post:** profile shows saved data.

#### UC-05 — Search and compare flights
**Actors:** UT-01, UT-04. **Task / FR:** T-02 / FR-07 to FR-09, FR-13. **Pre:** none.  
**Main:** 1. User enters origin, destination, date. 2. System returns cached offers or asks the travel API through the client. 3. User filters, sorts, compares airlines and opens details. 4. User selects a flight to book (UC-10) or add to a trip (UC-09).  
**A1** (step 2): cached result shown. **A2:** no offers, empty state. **A3** (step 4): guest must log in first. **E1** (step 2): provider fails or is throttled, mock data and a message. **E2** (step 1): invalid input, no search.  
**Post:** offers shown, nothing stored.

#### UC-06 — Search and compare hotels
**Actors:** UT-01, UT-04. **Task / FR:** T-03 / FR-10 to FR-13, FR-53. **Pre:** none.  
**Main:** 1. User enters city and dates. 2. System lists hotel offers. 3. User filters, sorts and compares prices. 4. User opens a hotel: room options, our average rating, external rating (labelled), recommendations. 5. User selects a room (UC-10) or adds the hotel to a trip.  
**A1** (step 3): no match, empty state. **A2** (step 5): guest must log in. **E1** (step 2): provider fails, mock data and message. **E2:** invalid dates.  
**Post:** a hotel record is stored when first booked, reviewed or used in a package.

#### UC-07 — Browse travel packages
**Actors:** UT-01. **Task / FR:** T-04 / FR-14, FR-53. **Pre:** a package exists.  
**Main:** 1. User opens the package list and searches. 2. System shows matches. 3. User opens a package. 4. System shows flights, hotels, activities, price, rating, reviews and recommendations. 5. User books it (UC-10).  
**A1:** no match, empty state. **A2:** guest must log in. **E1:** package deleted meanwhile, not-found message.  
**Post:** nothing changed.

#### UC-08 — Manage packages and offerings
**Actors:** UT-03. **Task / FR:** T-04, T-08 / FR-15, FR-32, FR-35. **Pre:** logged in as `ADMIN`.  
**Main:** 1. Admin opens the package page. 2. Admin creates, edits or deletes a package. 3. System validates and saves. 4. Public pages show the change.  
**A1:** same steps for the activity catalog. **A2:** deleting a package with bookings: it is no longer offered, bookings keep their snapshot. **E1:** invalid data, nothing saved. **E2:** non-admin, 403.  
**Post:** stored offers match the change.

#### UC-09 — Plan itinerary
**Actors:** UT-02. **Task / FR:** T-05 / FR-16 to FR-19. **Pre:** logged in.  
**Main:** 1. Traveler creates a trip with name, destination, dates. 2. System creates the days. 3. Traveler attaches flights, hotels, activities or free text and reorders them. 4. Traveler opens the day-by-day plan and print view.  
**A1:** edit or delete the trip or an item. **E1:** end date before start, no trip. **E2:** another user's trip, refused.  
**Post:** trip stored, visible only to its owner.

#### UC-10 — Create booking
**Actors:** UT-02. **Task / FR:** T-06 / FR-20, FR-21, FR-22. **Pre:** logged in, item selected.  
**Main:** 1. Traveler selects Book and gives the traveler count (and start date for a package). 2. System resolves the server-side price and creates a booking with one item, price snapshot, booking number and status `PENDING_PAYMENT`. 3. System shows the summary. 4. Traveler continues to payment (UC-11).
**A1:** traveler leaves; the booking waits until its deadline. **A2:** traveler cancels (UC-13). **A3:** if no matching shown price remains in memory, a current offer can produce a different booking price. **E1** (step 2): offer unavailable or currency differs, no booking. **E2:** not logged in, login first.
**Post:** booking in `PENDING_PAYMENT`.

#### UC-11 — Pay for booking
**Actors:** UT-02, UT-05, UT-06. **Task / FR:** T-07, T-11 / FR-26 to FR-29, FR-48, FR-50. **Pre:** own booking in `PENDING_PAYMENT`.  
**Main:** 1. Traveler selects Pay. 2. System creates a `PENDING` payment and redirects to the hosted checkout. 3. Traveler pays at the gateway. 4. A browser callback or an authenticated gateway webhook triggers result verification. 5. System sets payment `SUCCEEDED`, booking `CONFIRMED`, sends confirmation and receipt emails (UC-19) and shows the receipt.
**A1** (step 3): checkout closed, booking stays unpaid, traveler may retry. **E1** (step 4): payment fails, `FAILED`, booking stays `PENDING_PAYMENT`, new attempt makes a new payment. **E2:** repeated webhook ignored. **E3:** booking expired, no payment.  
**Post:** booking `CONFIRMED`, receipt exists.

#### UC-12 — View booking history
**Actors:** UT-02. **Task / FR:** T-06 / FR-24. **Pre:** logged in.  
**Main:** 1. Traveler opens My Bookings. 2. System lists own bookings with status. 3. Traveler opens one and sees summary, receipt and allowed actions.  
**A1:** no bookings, empty state. **E1:** another user's booking, refused.  
**Post:** nothing changed.

#### UC-13 — Cancel booking and refund
**Actors:** UT-02, UT-05, UT-06. **Task / FR:** T-06, T-07, T-11 / FR-25, FR-30, FR-49. **Pre:** own booking `PENDING_PAYMENT` or `CONFIRMED`.  
**Main:** 1. Traveler previews and confirms an eligible cancellation. 2. System sets `CANCELLED` and requests any eligible refund (`REFUND_PENDING`). 3. The gateway returns the refund result. 4. System records the result and sends the applicable emails.
**A1:** unpaid booking: no refund, only the cancellation email. **A2:** admin cancellation refunds the paid amount in full. **E1:** refund fails, `REFUND_FAILED`, logged, booking stays `CANCELLED` (UC-14). **E2:** final-state or policy-disallowed cancellation is refused.
**Post:** booking `CANCELLED`.

#### UC-14 — Retry failed refund
**Actors:** UT-03, UT-05. **Task / FR:** T-07, T-08 / FR-31. **Pre:** admin logged in, payment `REFUND_FAILED`.  
**Main:** 1. Admin selects the payment and Retry refund. 2. System sets `REFUND_PENDING` and requests the refund. 3. Gateway confirms. 4. System sets `REFUNDED` and sends the `REFUND` email.  
**A1:** none failed, empty list. **E1:** fails again, back to `REFUND_FAILED`. **E2:** non-admin, 403.  
**Post:** `REFUNDED` or still `REFUND_FAILED`.

#### UC-15 — Monitor users, bookings and statistics
**Actors:** UT-03. **Task / FR:** T-08 / FR-32 to FR-34, FR-37. **Pre:** admin logged in.  
**Main:** 1. Admin opens the dashboard. 2. System shows charts of users, bookings and revenue. 3. Admin searches bookings and may cancel or complete eligible bookings.
**A1:** no data, zero charts. **A2:** admin deactivates or reactivates a user. **A3:** admin deletes an eligible non-admin user; finished bookings remain detached. **E1:** non-admin, refused. **E2:** deletion is refused for an admin or a user with a pending-payment or confirmed booking.
**Post:** no booking is cancelled by the admin action.

#### UC-16 — Moderate reviews
**Actors:** UT-03. **Task / FR:** T-08, T-12 / FR-36. **Pre:** admin logged in, `PUBLISHED` review exists.  
**Main:** 1. Admin selects a review and Delete. 2. System sets `DELETED`. 3. System hides it and recalculates the average.  
**A1:** admin cancels. **E1:** already deleted, nothing to do. **E2:** non-admin, 403.  
**Post:** review hidden; the author cannot write another for that hotel or package.

#### UC-17 — Get recommendations
**Actors:** UT-02. **Task / FR:** T-09 / FR-38 to FR-41. **Pre:** logged in.  
**Main:** 1. Traveler stores budget level, travel style, cities, amenities. 2. Traveler opens a hotel or package page. 3. System builds the user vector from preferences and history, ranks items by cosine similarity. 4. System shows the best matches.  
**A1:** no history: popular or top-rated items. **E1:** invalid value, rejected. **E2:** fewer items than the list size, shows what exists.  
**Post:** same data gives same ranking.

#### UC-18 — Write review and rating
**Actors:** UT-02. **Task / FR:** T-12 / FR-51 to FR-53. **Pre:** logged in, `COMPLETED` booking for the hotel or package.  
**Main:** 1. Traveler opens the page and Write a review. 2. Traveler enters a comment and rating 1 to 5. 3. System checks the rules and publishes. 4. System updates the average.  
**A1:** hotel inside a booked package: review the package. **E1:** no completed booking, refused. **E2:** already reviewed (also if deleted), refused. **E3:** rating outside 1 to 5.  
**Post:** `PUBLISHED` review counted.

#### UC-19 — Send email notification
**Actors:** UT-06. **Task / FR:** T-11 / FR-47 to FR-50. **Pre:** triggering event (UC-01, 03, 11, 13, 14).  
**Main:** 1. System selects the email type and fills the template. 2. System sends it synchronously. 3. System records the notification as `SENT`.  
**A1:** development and tests use Mailpit. **E1:** provider fails, `FAILED`, the user's action is not undone.  
**Post:** one notification record exists.

#### UC-20 — Update booking statuses
**Actors:** UT-07. **Task / FR:** T-06 / FR-22, FR-23. **Pre:** bookings exist.  
**Main:** 1. Scheduler starts the check. 2. System sets `EXPIRED` on unpaid bookings past expiry. 3. System sets `COMPLETED` on confirmed bookings past the service date.  
**A1:** nothing to change. **E1:** booking in a final state is skipped. **E2:** run fails, next run repeats it.  
**Post:** statuses follow allowed transitions.

#### UC-21 — Run and deploy platform
**Actors:** UT-08. **Task / FR:** T-10 / FR-42 to FR-46. **Pre:** repository, Docker, cloud access.  
**Main:** 1. Member runs Docker Compose with the full-stack profile. 2. System starts backend, PostgreSQL, Mailpit; health and Swagger respond. 3. Member opens a pull request; CI runs. 4. Member merges; only the changed service deploys. 5. Scheduled backup runs; member restores it on a clean database.
**A1:** frontend-only or backend-only change deploys alone. **E1:** CI fails, merge blocked. **E2:** cloud credits missing, plan contingency. **E3:** restore fails, fix and repeat.  
**Post:** both services reachable, data kept.

#### UC-22 — Navigate application
**Actors:** UT-01, UT-02, UT-03. **Task / FR:** T-13 / FR-54. **Pre:** frontend deployed.  
**Main:** 1. User opens the application on desktop or phone. 2. System shows the shared layout with role-based navigation. 3. User selects an entry and the page opens in the same layout.  
**A1:** protected page without login, redirect. **E1:** backend call fails, error state. **E2:** unknown address, not-found page.  
**Post:** user on a consistent page.

#### UC-23 — Verify release end to end
**Actors:** UT-08. **Task / FR:** T-13, T-14, T-15 / FR-55 to FR-58. **Pre:** modules finished, integration environment deployed.  
**Main:** 1. Member builds a clean database from migrations only. 2. Member checks OpenAPI against endpoints and conventions. 3. Member runs traveler and admin flows on the cloud deployment. 4. Member records results in the Software Test Report.  
**A1:** a new member follows only the README. **E1:** a flow fails, its owner fixes it and the flow is repeated. **E2:** migrations do not build a clean database, add a new migration.  
**Post:** all flows pass, release ready for the demo.

---

## 4. User Interface Model

Ten historical wireframes illustrate the original workflows; similar screens are represented by one. They are not screenshots of the current redesign. The table maps each screen to user stories, plan components and requirements; current behavior is described in the text and implementation update above.

| Screen | Name | User stories | Plan component | Requirements / use cases |
|---|---|---|---|---|
| UI-01 | Login and registration | US-01, US-02 | WBS-1.2 | FR-01 to FR-04; UC-01 to UC-03 |
| UI-02 | Flight search and comparison | US-03, US-04 | WBS-2.4 | FR-07 to FR-09, FR-13; UC-05 |
| UI-03 | Hotel search results | US-05, US-06 | WBS-3.2 | FR-10 to FR-13; UC-06 |
| UI-04 | Hotel detail, reviews, recommendations | US-06, US-16, US-20 | WBS-3.2, 9.1, 12.2 | FR-12, FR-41, FR-51 to FR-53; UC-06, UC-17, UC-18 |
| UI-05 | Package list and detail | US-07, US-08 | WBS-4.2 | FR-14; UC-07 |
| UI-06 | Itinerary planner | US-09, US-10 | WBS-5.2 | FR-16 to FR-19; UC-09 |
| UI-07 | Booking summary and payment | US-11, US-12, US-13 | WBS-6.2, 7.2 | FR-20 to FR-22, FR-26, FR-29; UC-10, UC-11 |
| UI-08 | My Bookings and cancellation | US-12 | WBS-6.2 | FR-24, FR-25; UC-12, UC-13 |
| UI-09 | Admin dashboard | US-14, US-15 | WBS-8.2 | FR-31 to FR-37; UC-14 to UC-16 |
| UI-10 | Profile and preferences | US-02, US-16 | WBS-1.2, 9.1 | FR-05, FR-38; UC-04, UC-17 |

### 4.1 UI-01 — Login and registration

![4.1 UI-01 — Login and registration](images/ui01.png)

Guests reach it from the navigation bar. The left form logs in; the right form registers; forgot password sends the reset email. Errors appear under the form; after success the user returns to the previous page.

### 4.2 UI-02 — Flight search and comparison

![4.2 UI-02 — Flight search and comparison](images/ui02.png)

Anyone can search. The left panel filters and sorts; the table shows local times, stops and price with currency; Compare shows airlines side by side. A banner states when sample data replaces a failing provider.

### 4.3 UI-03 — Hotel search results

![4.3 UI-03 — Hotel search results](images/ui03.png)

The user enters city and dates and filters by price, rating and amenities. Each card shows board type, price with currency and the labelled external rating. View opens UI-04; Compare prices lists hotels side by side.

### 4.4 UI-04 — Hotel detail, reviews and recommendations

![4.4 UI-04 — Hotel detail, reviews and recommendations](images/ui04.png)

Room options show board, cancellation policy and price; Book starts a booking. Reviews separate our average from the external rating; the review form appears only with a completed booking. The right panel shows recommendations.

### 4.5 UI-05 — Package list and detail

![4.5 UI-05 — Package list and detail](images/ui05.png)

Visitors search and filter packages. Cards can show a cover, price and discount; details show package parts, departures and ratings. Booking requires login.

### 4.6 UI-06 — Itinerary planner

![4.6 UI-06 — Itinerary planner](images/ui06.png)

The trip is shown day by day. Items (flight, hotel, activity, free text) are added in the right panel, reordered or removed. Print view opens a printable plan. Only the owner can open it.

### 4.7 UI-07 — Booking summary and payment

![4.7 UI-07 — Booking summary and payment](images/ui07.png)

The summary shows booking number, item, snapshot price, status and expiry. Pay now redirects to the hosted checkout, so no card field exists here. After the gateway result is verified the booking shows `CONFIRMED` with a receipt; a failed payment can be retried.

### 4.8 UI-08 — My Bookings and cancellation

![4.8 UI-08 — My Bookings and cancellation](images/ui08.png)

The table lists own bookings with status and refund state. Actions depend on status: pay or cancel, receipt, review. Cancelling asks for confirmation and states the refund amount.

### 4.9 UI-09 — Admin dashboard

![4.9 UI-09 — Admin dashboard](images/ui09.png)

Admins see statistics and booking and user lists, including user search, activation controls and guarded deletion. The admin area also contains package, activity, review and landing-slide management.

### 4.10 UI-10 — Profile and preferences

![4.10 UI-10 — Profile and preferences](images/ui10.png)

Travelers edit their name and phone and store preferences (budget level, travel style, cities, amenities). Invalid values show errors; saved preferences change the next ranking.

---

## 5. Flow Diagrams

### 5.1 General Data Model

The following figures are historical analysis illustrations, not updated schema diagrams. For the migration-based model and relationship limitations see [ER Diagram v1.5](er/er-diagram_v1.5.md).

**Figure 1 — Overview**

![Figure 1 — Overview](images/er_overview.png)

**Figure 2 — Accounts and catalog**

![Figure 2 — Accounts and catalog](images/er_a.png)

**Figure 3 — Booking, payment, reviews, itinerary and email**

![Figure 3 — Booking, payment, reviews, itinerary and email](images/er_b.png)

| Group | Tables and purpose | Main relationships |
|---|---|---|
| Accounts | `users` (role `USER`/`ADMIN`, `is_active`), `password_reset_tokens` (hashed, single-use), `user_preferences` (budget 1 to 5, travel style), `preferred_cities`, `preferred_amenities` | A user has 0..* tokens and 0..1 preferences; preferences list cities and amenities. |
| Catalog | `hotels`, `amenities`, `hotel_amenities`, `activities`, `packages`, `package_hotels`, `package_activities`, `package_flights`, `package_departures`, `package_starting_options`, `package_days`, `landing_slides`, `uploaded_pictures` | Packages contain ordered items and starting options; uploaded pictures are stored in the database. |
| Booking and payment | `bookings` (unique booking number, snapshot, version), `payments` | A booking has 0..* payments; a flight and stay can share a checkout token. Finished bookings can remain after user deletion. |
| Reviews | `reviews` (rating 1 to 5, status) | A user writes 0..* reviews; a booking proves 0..1 review; a review is about one hotel or one package. |
| Itinerary | `trips`, `trip_days`, `itinerary_items` | A user plans 0..* trips; a trip has 1..* days; a day has 0..* items, optionally linked to a booking, hotel or activity. |
| Email | `email_notifications` | A user receives 0..*; optionally about a booking. |

Business rules: a booking has one item; a package flight may also have an offer snapshot in `package_flights` or a starting option. Reviews require an eligible booking. User deletion explicitly removes authored reviews and detaches finished bookings; it does not cascade-delete bookings or payments. Money includes a currency. See ER v1.5 for database foreign keys and constraints.

### 5.2 Important Data Considerations

| Interface | Format or mechanism | Reason | Validation and constraints |
|---|---|---|---|
| Frontend and backend | JSON over HTTPS REST, JWT bearer token, asynchronous calls | Standard, documented in OpenAPI | Bean Validation, ISO 8601, agreed error format, pagination |
| Backend and Duffel / LiteAPI | JSON over HTTPS behind provider interfaces; mock providers | One client, swappable, testable | Short cache; backoff on 429; provider-supplied offer expiry; local flight times; currency code kept |
| Backend and payment gateway | Hosted checkout, browser callback and authenticated JSON webhook | Card data never reaches our servers | Gateway result is retrieved before settlement; repeated notifications are handled idempotently |
| Backend and email | SMTP/Mailpit locally or Resend HTTPS when configured, synchronous | Simple, no queue needed | Result `SENT` or `FAILED` |
| Backend and PostgreSQL | SQL through JPA, Flyway migrations | Relational integrity | `CHECK` for status values, foreign keys, UTC timestamps |

Each external service sits behind one interface, so a failing provider can be replaced by mock data without changing other code.

### 5.3 Data Flow Diagrams

#### 5.3.1 Level 0

![5.3.1 Level 0](images/dfd0.png)

The platform is one process. The traveler or guest sends account data, searches, trips, bookings, payments, reviews and preferences and receives tokens, offers, itineraries, receipts and recommendations. The administrator sends offer data, user status, review deletions and refund retries and receives lists and statistics. The travel APIs return offers; a gateway callback or authenticated webhook triggers payment-result retrieval, and the email provider receives emails.

#### 5.3.2 Level 1

![5.3.2 Level 1](images/dfd1.png)

Ten processes decompose process 0: (1) accounts, (2) flight and hotel search, (3) packages and activities, (4) itineraries, (5) bookings, (6) payments and refunds, (7) reviews, (8) recommendations, (9) administration and statistics, (10) email notifications. Data stores: D1 users, D2 catalog (hotels, packages, activities), D3 trips, D4 bookings, D5 payments, D6 reviews, D7 preferences, D8 email notifications. Process 6 updates booking status in D4; process 5 sends refund requests to 6; process 9 reads D1, D4, D5, D6 and starts refund retries; processes 1, 5 and 6 ask process 10 to send emails. All external flows of Level 0 appear here.

#### 5.3.3 Level 2 — process 6, payments and refunds

![5.3.3 Level 2 — process 6, payments and refunds](images/dfd2.png)

Process 6 has five subprocesses. 6.1 starts a checkout: it reads the booking, writes a `PENDING` payment and redirects the traveler. 6.2 processes a callback or authenticated webhook and retrieves the gateway result; it updates payment and booking status idempotently and asks process 10 for emails. 6.3 requests refunds and records the direct gateway result; it receives requests from process 5 (cancellation) and from 6.4. 6.4 lets process 9 retry a `REFUND_FAILED` payment. 6.5 shows the receipt. The inputs and outputs match the parent: payment start, refund request, refund retry and gateway results in; checkout redirect, receipt, gateway requests, booking status, payment records and email requests out.
