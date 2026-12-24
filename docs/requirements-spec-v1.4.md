# Software Engineering — Requirements Specification

**Shahrud** · Group Bohemian Software · BLG 411E

## Cover Page

| Field | Details |
|---|---|
| **Course** | BLG 411E Software Engineering |
| **Report name** | Requirements Specification |
| **Project title** | Shahrud |
| **Group name / number** | Bohemian Software |
| **Group members** | Murat Toprak — 150230010, Mehmet Berkay Balcı — 150230090, İnci Ganbarlı — 912600268, Cumali Sarı — 150230038, Anıl Tevek — 110190202, Deniz Sipahi — 150230006 |
| **Instructor** | Tolga Ovatman |
| **Submission date** | 2026-11-16 |
| **Document version** | 1.4 |
| **Based on** | Project Charter v1.3, Project Plan v1.4 and Glossary v1.5; task and deliverable IDs remain from Plan v1.1; implementation reviewed at `6d14962` |

---

## Document Changelog

This section records plan changes affecting this report and its versions. The identifiers from plan v1.1 remain in use in the v1.2 plan supplement.

### Versions of this report

| Version | Date | Author | Change |
|---|---|---|---|
| 1.0 | 2026-11-06 | Cumali Sarı (Requirements Lead) | First release. Written from Charter v1.1, Project Plan v1.1 and Glossary v1.1; Plan v1.0 was compared to find what changed. |
| 1.1 | 2026-11-16 | Cumali Sarı (Requirements Lead) | Review fix: the 'Related requirements' of the scenarios SC-03, SC-06, SC-08, SC-09 and SC-12 and the 'User Stories Linked to the Project Plan' table were made consistent (for example FR-26 and FR-27 are now shown in SC-08, SC-09 and SC-12; WBS-2.2, 6.1, 8.1, 8.2, 12.1 and 13.1 now name the scenarios that show their requirements; WBS-9.1, 11.1, 12.2 and 13.1 also name the scenarios SC-04, SC-02, SC-04, SC-05 and SC-09 that show their requirements, so the links hold in both directions). The coverage matrix rows for T-03, T-06, T-09 and T-12 were updated accordingly. The decisions table and a closing note were removed from the changelog. |
| 1.2 | 2026-12-20 | Project team | Product name, package and itinerary capabilities, administration, deployment and implementation-status clarification. Existing IDs and historical acceptance goals remain traceable. |
| 1.3 | 2026-12-24 | Project team | Starting options, occupancy pricing, cost estimates, booking administration, cancellation terms and database-backed uploads. |
| 1.4 | 2026-12-24 | Project team | Documented shown-price reuse, provider repricing and booking payment deadlines; updated related interface behavior. |

### Project Plan changes (v1.0 of 2026-10-25 → v1.1 of 2026-10-30) and their effect here

| # | Area | Plan v1.0 | Plan v1.1 | Effect on this report |
|---|---|---|---|---|
| C-01 | Deliverable structure (Section 1.2) | 8 product-level deliverables: D-01 Backend REST API service, D-02 Web frontend, D-03 Database schema, D-04 External service integrations, D-05 Recommendation feature, D-06 Cloud deployment and CI/CD, D-07 Automated test suite, D-08 Documentation | 15 deliverables: one per feature module (D-01 Accounts, D-02 Flights, D-03 Hotels, D-04 Packages, D-05 Itinerary, D-06 Booking, D-07 Payment, D-08 Admin, D-09 Recommendation, D-10 Email, D-11 Reviews) and four shared ones (D-12 Frontend shell, D-13 Database schema, D-14 Platform/cloud/CI-CD, D-15 Documentation) | Every 'Related deliverable' cell uses the v1.1 IDs. The old IDs are not used anywhere, because the same ID now means a different deliverable (for example D-04 was integrations, now Packages). |
| C-02 | Task-to-deliverable mapping (Section 1.3) | Mostly D-01, D-02, D-04, D-07 for each module task (for example T-02 → D-01, D-02, D-04, D-07) | One module deliverable per task (for example T-02 → D-02, T-07 → D-07, T-10 → D-14, D-15, T-15 → D-01 to D-11, D-14, D-15) | Section 2.1 and the coverage matrix (3.4.1) use the v1.1 mapping. |
| C-03 | Acceptance criteria | Product-level criteria; the automated test suite was its own deliverable (D-07) | Module-level criteria plus one common rule: endpoints in Swagger/OpenAPI, backend and frontend tests passing in CI, pages working in a browser against the deployed backend. The test suite is no longer a deliverable; tests belong to each module and the Software Test Report belongs to D-15 | The 'Verification / acceptance condition' column states the module criterion and relies on the common rule (glossary: *definition of done*). |
| C-04 | New text in WBS notes and consistency check | — | Added a 'Link to the deliverables' paragraph and a check that every task maps to a deliverable and every deliverable to a task | No change to requirements; confirms the mapping in C-02. |
| C-05 | 'Changes since the approved charter' paragraph | Listed: reviews and ratings moved in scope (T-12), cookies added to out of scope, optional Android app removed | Paragraph removed; the same changes are already part of Charter v1.1 (Epic 11, out-of-scope list) | Reviews and ratings are treated as committed scope (FR-55 to FR-57); cookies and native apps are out of scope. |
| C-06 | Submission date and version | 2026-10-25, version 1.0 | 2026-10-30, version 1.1 | None. |
| C-07 | Editorial | — | T-13 row writes 'D15' | Read as D-15. |
| C-08 | Unchanged | Scope lists, 15 tasks (T-01 to T-15), 38 WBS activities with sizes, 11.81 man-weeks, schedule 2026-10-22 to 2026-12-23, risks R-01 to R-13, critical path | Same | T-xx and WBS-x.y IDs are used without change. |

---

## 1. Introduction

**Project.** Shahrud is a travel platform for flight and hotel search, packages, itineraries, bookings, sandbox payments, emails, reviews and recommendations. Administrators manage offerings, users and landing slides. The Spring Boot backend, PostgreSQL database and React frontend can be deployed separately.

**Purpose of this document.** It states what the system shall do (functional requirements), how well it shall do it (non-functional requirements), who uses it (user types, scenarios, user stories) and how users reach their goals (use case diagrams and detailed use cases). It is the input for the Requirement Analysis Report (due 2026-11-23).

**Conventions.**

- IDs: `FR-##` functional requirement, `NFR-##` non-functional requirement, `UT-##` user type, `P-##` persona, `SC-##` scenario, `UC-##` use case. `T-##`, `D-##` and `WBS-#.#` come from Project Plan v1.1.
- Terms, role values and status values follow Glossary v1.4: roles `USER` and `ADMIN`; booking status `PENDING_PAYMENT`, `CONFIRMED`, `COMPLETED`, `CANCELLED`, `EXPIRED`; payment status `PENDING`, `SUCCEEDED`, `FAILED`, `REFUND_PENDING`, `REFUNDED`, `REFUND_FAILED`; review status `PUBLISHED`, `DELETED`.
- Priority: every feature in the charter is committed and there are no stretch goals, so all requirements are **Must**.
- Out of scope: chatbot, live payments, real ticket or room issuance, native mobile apps, microservice-per-feature and Kubernetes, database replication, SMS and push notifications, multi-language and currency conversion, cookie tracking and banners, visa/insurance/loyalty.

**Organization.** Section 2 lists requirements. Section 3 contains user types (3.1), scenarios and user stories (3.2), use case diagrams (3.3), and detailed use cases with a coverage matrix (3.4).

---

## 2. System Requirements

### 2.1 Functional Requirements

Every requirement is linked to a task of Project Plan Section 1.3 and to the deliverable(s) that task maps to in v1.1. Besides the criterion shown, a module is accepted only when its endpoints are in Swagger/OpenAPI, its tests pass in CI, and its pages work in a browser against the deployed backend.

The table describes requirements and acceptance goals, not proof that each goal has been achieved. Current implementation details and known limitations are recorded after the table.

| ID | Task | Deliverable | Functional requirement | Priority | Verification / acceptance |
|---|---|---|---|---|---|
| FR-01 | T-01 | D-01, D-13 | The system shall create a `USER` account when a guest submits a unique email, a valid password and a name; the account is active immediately. | Must | Registration succeeds; duplicate email and invalid input are rejected with clear errors. |
| FR-02 | T-01 | D-01 | The system shall authenticate a registered user by email and password and issue a signed JWT. | Must | Valid login opens protected pages; wrong password returns 401. |
| FR-03 | T-01 | D-01 | The system shall end the user's session on logout so that protected pages and endpoints are unavailable until the next login. | Must | After logout, protected pages redirect to the login page. |
| FR-04 | T-01 | D-01 | The system shall email a password reset link on request and let the user set a new password through a valid link. | Must | New password works for login; invalid or expired link is rejected. |
| FR-05 | T-01 | D-01 | The system shall let a logged-in user view and edit their own profile data. | Must | Edited data is shown again after reload; other users' profiles are not reachable. |
| FR-06 | T-01 | D-01 | The system shall refuse unauthenticated requests to protected endpoints (401) and wrong-role requests (403), and shall let a `USER` see only their own trips, bookings and reviews. | Must | Automated tests for 401, 403 and data isolation on every protected endpoint. |
| FR-07 | T-02 | D-02 | The system shall search flights by origin, destination and date through the single travel API client and list the flight offers. | Must | Search returns offers (travel API client mocked in tests). |
| FR-08 | T-02 | D-02 | The system shall let the user filter flight results (airline, price range, departure time) and sort them (price, duration, departure time). | Must | Filtered and sorted lists match the chosen criteria. |
| FR-09 | T-02 | D-02 | The system shall show flight offers of different airlines side by side so that the user can compare prices. | Must | Comparison view shows price per airline for the same route and date. |
| FR-10 | T-02 | D-02 | The system shall show a detail view of a selected flight offer. | Must | Detail page shows airline, times and price. |
| FR-11 | T-02, T-03 | D-02, D-03 | The system shall return the agreed fallback data together with a clear message when the travel API is unavailable or limited. | Must | Test with the travel API client mocked to fail shows fallback data and message. |
| FR-12 | T-03 | D-03 | The system shall search hotels by city and dates through the single travel API client and list the hotel offers. | Must | Search returns hotels for the city and dates. |
| FR-13 | T-03 | D-03 | The system shall let the user filter hotel results by price, rating and amenities and sort them. | Must | Results match every selected filter. |
| FR-14 | T-03 | D-03 | The system shall show hotel offers side by side so that the user can compare prices. | Must | Comparison view shows price per hotel. |
| FR-15 | T-03 | D-03 | The system shall show a hotel detail view with its room options and their prices. | Must | Detail page lists room options. |
| FR-16 | T-04 | D-04 | The system shall let any visitor browse and search travel packages. | Must | Search by destination or keyword returns matching packages. |
| FR-17 | T-04 | D-04 | The system shall show package flights, hotels, activities, price and average rating, and allow selection of an available starting option and departure. | Must | The chosen option controls the displayed flight, capacity and party price; before selection a starting price is shown. |
| FR-18 | T-04 | D-04, D-13 | The system shall let an `ADMIN` manage packages, dated starting flights, optional return flights, capacity, occupancy prices and component cost estimates; other users cannot change them or access cost snapshots. | Must | Admin changes persist; non-admin access to writes and component costs is refused. |
| FR-19 | T-05 | D-05, D-13 | The system shall let a user create, edit and delete a trip with a name, destination and start and end dates. | Must | Trip appears in the user's trip list; deletion removes it. |
| FR-20 | T-05 | D-05 | The system shall organize a trip into days within its date range. | Must | Days are listed in date order. |
| FR-21 | T-05 | D-05 | The system shall let the user attach, reorder and remove itinerary items (`FLIGHT`, `HOTEL`, `ACTIVITY`, or free text) on a day. | Must | Items appear on the chosen day in the chosen order. |
| FR-22 | T-05 | D-05 | The system shall show the day-by-day plan of a trip and shall make a trip visible only to its owner. | Must | Another user's request for the trip is refused. |
| FR-23 | T-05 | D-05 | The system shall provide a print view of the itinerary. | Must | Print view shows all days and items without navigation elements. |
| FR-24 | T-06 | D-06, D-13 | The system shall create a booking for exactly one booking item (`FLIGHT`, `HOTEL` or `PACKAGE`) with a stored price snapshot and status `PENDING_PAYMENT`. | Must | Later price changes do not change the booking; one item per booking. |
| FR-25 | T-06 | D-06 | The system shall show a booking summary before payment. | Must | Summary shows item, snapshot price and status. |
| FR-26 | T-06 | D-06 | The system shall move a booking only along the allowed status transitions: `PENDING_PAYMENT` → `CONFIRMED`, `CANCELLED` or `EXPIRED`; `CONFIRMED` → `CANCELLED` or `COMPLETED`; final states never change. | Must | Unit tests for every allowed and forbidden transition. |
| FR-27 | T-06 | D-06 | The system shall set `EXPIRED` on an unpaid booking after its expiry time and `COMPLETED` on a confirmed booking after its service date, by a scheduled check. | Must | Scheduled check test with fixed dates. |
| FR-28 | T-06 | D-06 | The system shall list a user's own bookings with their statuses (My Bookings). | Must | List contains only the user's bookings. |
| FR-29 | T-06 | D-06 | The system shall let travelers cancel eligible own bookings and administrators cancel eligible bookings, applying the appropriate refund policy. | Must | Final-state cancellations and cancellations disallowed by the applicable terms are refused. |
| FR-30 | T-07 | D-07 | The system shall start a payment for a booking through the gateway's hosted checkout in sandbox mode and record it as `PENDING`; card details shall never reach our servers. | Must | Checkout opens at the gateway; no card data in requests or logs. |
| FR-31 | T-07 | D-07 | The system shall verify the payment result with the gateway: success gives `SUCCEEDED` and `CONFIRMED`; failure gives `FAILED` and the booking stays `PENDING_PAYMENT`; a new attempt creates a new payment record. | Must | Sandbox payment confirms the booking only after gateway verification. |
| FR-32 | T-07 | D-07 | The system shall process a repeated (replayed) webhook without changing the result twice. | Must | Webhook replay test gives the same final state. |
| FR-33 | T-07 | D-07 | The system shall show a receipt after a successful payment. | Must | Receipt shows booking, amount and date. |
| FR-34 | T-07 | D-07 | The system shall request any eligible refund through the gateway when a paid booking is cancelled, with payment status `REFUND_PENDING`, then `REFUNDED` or `REFUND_FAILED` according to the gateway response; the booking stays `CANCELLED`. | Must | Sandbox refund test; failed refund is logged. |
| FR-35 | T-07, T-08 | D-07, D-08 | The system shall let an `ADMIN` retry a payment in `REFUND_FAILED`, which sets it to `REFUND_PENDING`. | Must | Retry creates a new gateway refund request; non-admin refused. |
| FR-36 | T-08 | D-08 | The system shall allow only an `ADMIN` to open admin pages and admin endpoints. | Must | `USER` and guest requests are refused. |
| FR-37 | T-08 | D-08 | The system shall let an `ADMIN` search users, deactivate or reactivate accounts, and delete eligible non-admin accounts. | Must | Open bookings and admin-account safeguards are enforced; finished bookings are retained without their user link. |
| FR-38 | T-08 | D-08 | The system shall let an `ADMIN` search bookings and cancel or complete eligible bookings. | Must | Searches and permitted actions respect booking state. |
| FR-39 | T-08 | D-08 | The system shall let an `ADMIN` add, edit and delete locally managed offerings (the activity catalog). | Must | Changes appear in packages and itineraries. |
| FR-40 | T-08, T-12 | D-08, D-11 | The system shall let an `ADMIN` delete a review (`PUBLISHED` → `DELETED`); a deleted review is not shown and not counted in the average rating. | Must | Deleted review disappears from the page and the average. |
| FR-41 | T-08 | D-08 | The system shall show an `ADMIN` statistics for users, bookings and revenue as charts. | Must | Chart values equal database counts and sums. |
| FR-42 | T-09 | D-09 | The system shall let a user store preferences: budget level (1 to 5), travel style, preferred cities and preferred amenities. | Must | Stored preferences are shown again. |
| FR-43 | T-09 | D-09 | The system shall rank hotels and packages for a user by cosine similarity between item feature vectors and the user's preference and booking-history vector. | Must | Unit tests with fixed data produce the expected ranking. |
| FR-44 | T-09 | D-09 | The system shall show a popular or top-rated list to a user without history. | Must | New user receives the fallback list. |
| FR-45 | T-09 | D-09 | The system shall show the recommended-for-you component on hotel and package pages. | Must | Component is visible on both page types. |
| FR-46 | T-10 | D-14, D-15 | The system shall publish OpenAPI/Swagger documentation of every backend endpoint and a health endpoint. | Must | Swagger page lists all endpoints; health returns OK. |
| FR-47 | T-10 | D-14 | The system shall support running the backend, PostgreSQL and Mailpit locally with the Docker Compose full-stack profile. | Must | Fresh checkout runs from README instructions. |
| FR-48 | T-10 | D-14 | The system shall deploy frontend and backend independently, with separately configured persistent database storage. | Must | Separate deployments work and database data survives a backend redeploy. |
| FR-49 | T-10 | D-14 | The system shall run the tests in a separate CI workflow for the backend and for the frontend on every pull request. | Must | Both workflows run and are green on main. |
| FR-50 | T-10 | D-14 | The system shall back up the database on a schedule to cloud storage, and a backup shall be restorable on a clean database. | Must | One restore tested and recorded. |
| FR-51 | T-11 | D-10 | The system shall send `REGISTRATION` and `PASSWORD_RESET` emails. | Must | Emails arrive in Mailpit (tests) and at the provider (deployed). |
| FR-52 | T-11 | D-10 | The system shall send `BOOKING_CONFIRMATION` and `PAYMENT_RECEIPT` emails when a booking is confirmed. | Must | Both emails sent after a sandbox payment. |
| FR-53 | T-11 | D-10 | The system shall send `CANCELLATION` and `REFUND` emails when a booking is cancelled and when its refund result is known. | Must | Emails sent after cancellation and refund. |
| FR-54 | T-11 | D-10 | The system shall store each email as an email notification with type, recipient and status `QUEUED`, `SENT` or `FAILED`. | Must | Record exists for each sent email. |
| FR-55 | T-12 | D-11 | The system shall let a user write a review with a rating (whole number 1 to 5) for a hotel or package only if they have a `COMPLETED` booking for it. | Must | Review without completed booking is refused. |
| FR-56 | T-12 | D-11 | The system shall allow one review per user per hotel or package (also after deletion) and one per booking, and shall review a hotel inside a package only through the package. | Must | Second review and package-hotel review are refused. |
| FR-57 | T-12 | D-11 | The system shall show published reviews and the average rating on hotel and package pages. | Must | Average equals the mean of `PUBLISHED` ratings. |
| FR-58 | T-13 | D-12 | The system shall provide a shared frontend shell (routing, layout, navigation, theme, shared components, API wrapper, protected routes) that works on desktop and phone-size screens. | Must | Every module page uses the shell; walkthrough on both sizes. |
| FR-59 | T-13 | D-13 | The PostgreSQL schema shall be built from Flyway migrations and documented in the current ER model. | Must | Clean PostgreSQL database built from migrations alone. |
| FR-60 | T-13 | D-15 | The system shall follow the API conventions for paths, JSON, errors, IDs, pagination and roles. | Must | Review of endpoints against the conventions document. |
| FR-61 | T-14 | D-15 | The project shall provide a README, OpenAPI file, glossary, ER and design diagrams and decision log so that a new member can run the system locally; the OpenAPI file shall match the implemented endpoints. | Must | New member runs the system from the README alone. |
| FR-62 | T-15 | D-01 to D-11, D-14, D-15 | The system shall allow all traveler and admin flows to be completed end to end on the cloud deployment. | Must | Integration test run and demo scenario pass. |

**Functional requirement notes:**

- The flight filters and sort options in FR-08 are an assumption, because the Project Plan names no flight filters; the Flights module owner confirms them.
- One booking has exactly one item; a traveler-built itinerary may create separate bookings for its bookable parts.
- A gateway-verified result confirms payment, never the browser redirect alone. Both travelers and administrators can cancel eligible bookings under their respective rules.
- Dates use ISO 8601. Offers carry their provider currency; package currency must match the configured system currency.
- The development stub user is used only until WBS-1.1 is merged and must not exist in the deployed system.
- FR-11 depends on the travel API client (WBS-2.2); FR-31 and FR-34 depend on the booking API (WBS-6.1) and a publicly reachable deployment (WBS-10.3).

**Current implementation supplement (2026-12-20):**

- **FR-16–18 / T-04:** Package cards can show a cover image, discount and starting-country filter. Admins configure future departures and capacity, ordered flight, hotel and activity entries, day text, places and photos. The hotel picker searches by city, dates and occupancy and selects a search result. Only active packages with a future departure are publicly returned; deleting a package deactivates it.
- **FR-16–18 / T-04 (2026-12-24):** Each starting option has a flight, date, capacity, one- and two-adult prices and an optional return flight. Matching options are filtered by starting country. A booking uses the chosen option; the form accepts one or two adults and up to 15 children. Each child is charged the selected adult price per person. Hotel quotes for one and two adults and flight costs are stored as admin-only snapshots; different currencies are shown separately and selling prices remain editable. Estimates may be incomplete.
- **FR-19–24 / T-05–06:** Trips are stored by the backend. A traveler-built saved package is kept in the current browser's local storage; bookable itinerary parts create separate bookings. A flight and stay may share a checkout. Browser storage is not cross-device synchronization.
- **FR-24–27 / T-06 (2026-12-24, `6d14962`):** The server keeps eligible recently shown flight and hotel offers in process memory for up to 30 minutes. At booking it reuses a matching stored price when available; otherwise it obtains a current provider offer and saves its price, which can differ from the earlier display. A different currency is rejected. The default pending-payment window is one hour, including packages; a future flight-offer expiry earlier than that deadline shortens it. Windows are configurable, and a server restart clears shown prices. These are implementation facts, not a guarantee of external provider availability.
- **FR-37 / T-08:** Deletion is refused for admin accounts and users with `PENDING_PAYMENT` or `CONFIRMED` bookings. The deleted user's trips, authored reviews, email records and reset tokens are removed; finished bookings remain detached. Administrators can manage landing slides.
- **FR-46, FR-50, FR-61 / T-10, T-14:** The repository's static OpenAPI file needs reconciliation with newer controllers; consult generated Swagger for current endpoints. New uploaded pictures use the database; database persistence, scheduled backups and a restore have not been verified here.
- These notes record observed behavior, not a passed acceptance test or an approval of changed project commitments.

### 2.2 Non-functional Requirements

The values below are the ones agreed in Project Plan Section 1.4; no other thresholds were invented.

| ID | Quality attribute | Non-functional requirement | Applies to | Verification / measurement |
|---|---|---|---|---|
| NFR-01 | Security | The system shall store passwords only as salted hashes. | FR-01, FR-02, FR-04 | Review of the user table and tests that no plain password is stored or logged. |
| NFR-02 | Security | The system shall check the JWT and the role on every protected endpoint, and shall check the `ADMIN` role on every admin endpoint. | FR-06, FR-18, FR-35 to FR-41 | Automated tests for unauthenticated and forbidden access on each admin endpoint. |
| NFR-03 | Security | The system shall never store or log card data; payment uses the gateway's hosted checkout. | FR-30 | Inspection of requests, database fields and logs during a sandbox payment. |
| NFR-04 | Security | The system shall keep no secrets in Git (`.env` ignored, `.env.example` provided), shall not expose the database port to the public internet, and shall serve public URLs over HTTPS. | Whole system | Pull request checklist item for secrets; manual check of open ports and HTTPS on the deployed environment. |
| NFR-05 | Performance | Search and list pages shall respond within 2 seconds for typical queries under demo load of about 20 concurrent users. | FR-07, FR-12, FR-16, FR-28 | Simple load script on the deployed environment; result recorded in the Software Test Report. |
| NFR-06 | Performance | The system shall cache travel API results for a short time to respect free-tier rate limits. | FR-07, FR-12 | Test showing that a repeated search within the cache time does not call the travel API again. |
| NFR-07 | Usability | The frontend shall be responsive, use one consistent theme and shared components, show clear error and empty states, and let a traveler complete the main flow (search, book, pay) in few steps. | `UT-02`, `UT-01`, FR-58 | Walkthrough of the main flows on desktop and phone-size screens, plus feedback from at least three people outside the team. |
| NFR-08 | Reliability | The system shall keep working with fallback data and a clear message when the travel API is unavailable. | FR-11 | Test with the travel API client mocked to fail. |
| NFR-09 | Reliability | Booking and payment statuses shall stay consistent, including when the gateway repeats a webhook. | FR-26, FR-31, FR-32 | Transition unit tests and a webhook replay test. |
| NFR-10 | Reliability | The system shall back up the database daily, and the restore shall have been tested. | FR-50 | One successful restore recorded in the Software Test Report. |
| NFR-11 | Maintainability / testability | The code shall have one package per module, be written test-first, be reviewed by a member of another module, and run its tests in CI on every pull request. | Whole system | CI results, pull request review history, test coverage reported per module. |
| NFR-12 | Deployability | Frontend and backend shall deploy independently, database data shall survive a backend deployment, and configuration shall come from environment variables. | FR-48 | Frontend-only and backend-only deployments checked; data survives a backend redeploy. |
| NFR-13 | Privacy | The system shall use no cookie-based tracking and show no cookie banner, and shall store only the data needed for accounts, bookings and reviews. | Whole system | Review of stored fields against the ER diagram before the Software Design Report. |
| NFR-14 | Data consistency | The system shall use ISO 8601 for dates and times, store instants in UTC, and support one currency at a time. | Whole system | API tests on date formats; no currency conversion exists. |

**Non-functional requirement notes / assumptions:**

- 'Demo load' means about 20 concurrent users, as in the Project Plan. 'Typical queries' are the searches used in the demo scenarios.
- The 2-second target is measured on the deployed environment, not on a developer machine.
- Payments run in sandbox/test mode only; live payments are out of scope.
- Supported environments: current desktop and mobile web browsers (responsive web application only); no native mobile application.

---

## 3. Use Cases

### 3.1 User Types

| ID | User type / actor | Description and responsibilities | Goals / typical actions | Related requirements |
|---|---|---|---|---|
| UT-01 | Guest | A visitor who is not logged in. | Browse public pages (flights, hotels, packages); register; log in; reset a password. | FR-01 to FR-04, FR-07 to FR-17 |
| UT-02 | Traveler (`USER`) | A registered end user, leisure or business. Sees only their own trips, bookings and reviews. | Search and compare, plan trips, book, pay, cancel, review, receive recommendations. | FR-02 to FR-17, FR-19 to FR-34, FR-42 to FR-45, FR-55 to FR-57 |
| UT-03 | Administrator (`ADMIN`) | Travel agency staff. Has the traveler features plus admin pages and endpoints. | Manage packages and offerings, view users and bookings, moderate reviews, retry failed refunds, read statistics. | FR-18, FR-35 to FR-41 |
| UT-04 | Public travel API (external system) | Source of flight and hotel offers, reached only through the travel API client. | Return offers for a search; may be unavailable or rate-limited. | FR-07, FR-11, FR-12 |
| UT-05 | Payment gateway (external system) | Provides hosted checkout, refunds and webhooks in sandbox mode. | Process payments and refunds; call the webhook with the result. | FR-30 to FR-35 |
| UT-06 | Email delivery provider (external system; Mailpit in development) | Delivers transactional emails. | Accept and deliver emails sent by the backend. | FR-51 to FR-54 |
| UT-07 | Scheduler (system actor) | Time-based checks inside the backend. | Set `EXPIRED` and `COMPLETED` on bookings; run database backups. | FR-27, FR-50 |
| UT-08 | Team member (developer or operator) | A member of the development team. | Run the system locally, deploy, restore backups, verify the release. | FR-46 to FR-50, FR-61, FR-62 |

**Access or role distinctions:** a guest may browse but cannot book, plan trips or review. A `USER` cannot reach admin endpoints (403). An `ADMIN` can search bookings and cancel or complete eligible ones. External systems and the scheduler have no login.

### 3.2 User Scenarios

The personas are fictional and exist only to make the scenarios readable.

| ID | Persona | Description |
|---|---|---|
| P-01 | Elif Demir | 28-year-old leisure traveler who plans city trips with friends, uses phone and laptop, and wants everything in one place. |
| P-02 | Kerem Aksoy | Business traveler who needs to compare flight prices fast and keep receipts. |
| P-03 | Selin Yıldız | Staff member of a small travel agency who manages packages and watches bookings. |
| P-04 | Berk Kaya | Member of the development team who deploys and checks the platform. |

**SC-01 — Creating an account and logging in**  
**Persona:** P-01 — Elif Demir  
**Related requirements:** FR-01, FR-02, FR-03, FR-05, FR-06, FR-51

Elif visits the site as a guest and wants to save trips later. She fills in the registration form with her email, a password and her name. The system creates her account, which is active at once, and sends a registration email. She logs in, edits her profile, and logs out at the end of the session. The scenario ends when protected pages ask her to log in again.

**SC-02 — Resetting a forgotten password**  
**Persona:** P-01 — Elif Demir  
**Related requirements:** FR-04, FR-51

A week later Elif cannot remember her password. She asks for a reset on the login page. The system sends an email with a reset link. She opens the link, sets a new password and logs in with it. The scenario ends with her logged in.

**SC-03 — Comparing flights**  
**Persona:** P-02 — Kerem Aksoy  
**Related requirements:** FR-07 to FR-11

Kerem needs a flight from Istanbul to another city on a given date. He enters origin, destination and date. The system asks the travel API through its client and lists offers. He filters by airline and sorts by price, compares airlines side by side and opens one flight's details. If the travel API is down, the system shows fallback data with a message. The scenario ends when he selects a flight.

**SC-04 — Finding a hotel**  
**Persona:** P-01 — Elif Demir  
**Related requirements:** FR-12 to FR-15, FR-45, FR-57

Elif searches hotels by city and dates, filters by price, rating and a pool amenity, and compares prices. She opens a hotel to see its room options, its average rating and a recommended-for-you list. The scenario ends when she chooses a room option.

**SC-05 — Browsing travel packages**  
**Persona:** P-01 — Elif Demir  
**Related requirements:** FR-16, FR-17, FR-57

Elif prefers a ready-made option. She browses and searches packages by destination and opens one to see its flights, hotels, activities, price and average rating. The scenario ends when she decides to book it or to add its parts to a trip.

**SC-06 — Managing packages and offerings**  
**Persona:** P-03 — Selin Yıldız  
**Related requirements:** FR-18, FR-36, FR-39

Selin logs in as an administrator. She adds a new activity to the catalog, creates a package that uses it, later edits the price, and deletes an outdated package. A traveler who tries the same admin request is refused. The scenario ends when the public package list shows her changes.

**SC-07 — Planning an itinerary**  
**Persona:** P-01 — Elif Demir  
**Related requirements:** FR-19 to FR-23

Elif creates a trip with a name, destination and dates. The system creates the days. She attaches a flight, a hotel and two activities, reorders items, adds a free-text note, and prints the plan. The scenario ends with a printed day-by-day itinerary that only she can see.

**SC-08 — Booking and paying**  
**Persona:** P-02 — Kerem Aksoy  
**Related requirements:** FR-24 to FR-28, FR-30 to FR-33, FR-52, FR-54

Kerem books the selected flight. The system stores the price snapshot and sets `PENDING_PAYMENT`. He checks the booking summary and pays on the gateway's hosted checkout in sandbox mode. The gateway calls the webhook; the booking becomes `CONFIRMED`, a receipt is shown, and confirmation and receipt emails are sent and stored as email notifications. The booking moves only along the allowed status transitions: if Kerem had not paid in time, a scheduled check would have set it to `EXPIRED`. He sees the booking in My Bookings.

**SC-09 — Cancelling a paid booking**  
**Persona:** P-02 — Kerem Aksoy; **Actor 2:** P-03 — Selin Yıldız  
**Related requirements:** FR-26, FR-29, FR-34, FR-35, FR-53

Kerem's plans change and he cancels a confirmed booking. The system sets it to `CANCELLED` (an allowed status transition), asks the gateway for a refund and sends a cancellation email. If the refund fails (`REFUND_FAILED`), Selin sees it on the admin page and retries it. When the gateway confirms the refund, a refund email is sent.

**SC-10 — Monitoring and moderating**  
**Persona:** P-03 — Selin Yıldız  
**Related requirements:** FR-36 to FR-38, FR-40, FR-41

Selin opens the dashboard, checks users and bookings, and reads the statistics charts for users, bookings and revenue. She finds an inappropriate review and deletes it. The review disappears from the hotel page and the average rating changes.

**SC-11 — Receiving recommendations**  
**Persona:** P-01 — Elif Demir  
**Related requirements:** FR-42 to FR-45

Elif stores a budget level, a travel style and favorite cities. On hotel and package pages she sees a recommended-for-you list ranked by similarity to her preferences and booking history. A new user without history sees popular or top-rated items instead.

**SC-12 — Reviewing a completed trip**  
**Persona:** P-01 — Elif Demir  
**Related requirements:** FR-26, FR-27, FR-55 to FR-57

After her hotel stay, a scheduled check sets the booking from `CONFIRMED` to `COMPLETED`. Elif writes a review with a rating of 4. The system publishes it and updates the average rating. When she tries to review the same hotel again, the system refuses.

**SC-13 — Running and releasing the platform**  
**Persona:** P-04 — Berk Kaya  
**Related requirements:** FR-46 to FR-50, FR-58 to FR-62

Berk clones the repository, follows the README and starts the system with Docker Compose. He checks the Swagger page, merges a pull request that triggers the CI workflow, deploys the frontend alone, then the backend alone, and verifies that the database kept its data. Before the demo he restores a backup on a clean database and runs the end-to-end flows on the cloud deployment.

#### User Stories Linked to the Project Plan

One row per WBS activity of Project Plan v1.1 (38 activities). Technical activities that have no end-user behavior say so and name the requirement they support. Every requirement in a row is demonstrated in at least one of the scenarios named in that row, and every scenario that demonstrates a requirement of a row is named in that row.

| Scenario | WBS activity | User story | Requirements |
|---|---|---|---|
| SC-01, SC-02 | WBS-1.1 | As a traveler, I want to register, log in and reset my password so that I have my own protected account; as an administrator, I want role checks so that only I can use admin features. | FR-01 to FR-06 |
| SC-01, SC-02 | WBS-1.2 | As a traveler, I want login, registration and profile pages so that I can manage my account in the browser. | FR-01 to FR-05 |
| SC-03 | WBS-2.1 | Technical activity (research of the travel API, limits and fallback data plan); supports FR-07, FR-11. | FR-11 |
| SC-03, SC-04 | WBS-2.2 | Technical activity (single travel API client and shared offer models, mocked in tests); supports FR-07, FR-12. | FR-07, FR-12 |
| SC-03 | WBS-2.3 | As a traveler, I want to search, filter, sort and compare flights so that I find the cheapest suitable flight. | FR-07 to FR-09 |
| SC-03 | WBS-2.4 | As a traveler, I want flight pages with results, filters and details so that I can choose a flight in the browser. | FR-08 to FR-10 |
| SC-04 | WBS-3.1 | As a traveler, I want to search, filter and compare hotels by city and dates so that I find a suitable hotel. | FR-12 to FR-14 |
| SC-04 | WBS-3.2 | As a traveler, I want hotel pages with room options and details so that I can pick a room. | FR-13 to FR-15 |
| SC-05, SC-06 | WBS-4.1 | As a traveler, I want to browse and search packages; as an administrator, I want to create, edit and delete packages so that the offer stays current. | FR-16, FR-18 |
| SC-05 | WBS-4.2 | As a traveler, I want package list and detail pages so that I can compare ready-made trips. | FR-16, FR-17 |
| SC-07 | WBS-5.1 | As a traveler, I want to create trips, days and items so that my plan is saved and private. | FR-19 to FR-22 |
| SC-07 | WBS-5.2 | As a traveler, I want a day-by-day planner and a print view so that I can carry my plan. | FR-21 to FR-23 |
| SC-08, SC-09, SC-12 | WBS-6.1 | As a traveler, I want to book a flight, hotel or package with a fixed price so that later price changes do not affect me, and to cancel it when my plans change. | FR-24, FR-26 to FR-29 |
| SC-08, SC-09 | WBS-6.2 | As a traveler, I want a booking summary, My Bookings and cancel pages so that I see and control my bookings. | FR-25, FR-28, FR-29 |
| SC-08 | WBS-7.1 | Technical activity (sandbox account, hosted checkout and webhook flow documented); supports FR-30 to FR-32. | FR-30 to FR-32 |
| SC-08, SC-09 | WBS-7.2 | As a traveler, I want to pay safely at the gateway, get a receipt and get a refund on cancellation so that my card data stays protected. | FR-30 to FR-34 |
| SC-06, SC-09, SC-10 | WBS-8.1 | As an administrator, I want admin-only endpoints for users, bookings, review deletion, refund retry and statistics so that I can run the offer. | FR-35 to FR-41 |
| SC-06, SC-10 | WBS-8.2 | As an administrator, I want dashboard pages for users, bookings and package management, and charts, so that I can run the offer and see users, bookings and revenue at a glance. | FR-18, FR-36 to FR-38, FR-41 |
| SC-04, SC-11 | WBS-9.1 | As a traveler, I want recommended hotels and packages so that I find suitable options faster. | FR-42 to FR-45 |
| SC-13 | WBS-10.1 | As a team member, I want a backend skeleton with Swagger and Docker Compose so that I can run the system locally. | FR-46, FR-47 |
| SC-13 | WBS-10.2 | As a team member, I want separate CI pipelines so that every pull request is tested. | FR-49 |
| SC-13 | WBS-10.3 | As a team member, I want frontend and backend deployed separately so that either can be updated alone. | FR-48 |
| SC-13 | WBS-10.4 | As a team member, I want scheduled backups and a tested restore so that data is not lost. | FR-50 |
| SC-01, SC-02, SC-08, SC-09 | WBS-11.1 | As a traveler, I want emails for registration, password reset, booking, payment, cancellation and refund so that I have written proof. | FR-51 to FR-54 |
| SC-10, SC-12 | WBS-12.1 | As a traveler with a completed booking, I want to review and rate a hotel or package; as an administrator, I want to delete reviews. | FR-40, FR-55, FR-56 |
| SC-04, SC-05, SC-12 | WBS-12.2 | As a traveler, I want a review form, a review list and the average rating on hotel and package pages so that I can decide with others' experience. | FR-55 to FR-57 |
| SC-08, SC-09, SC-12 | WBS-13.1 | Technical activity (glossary and status values); supports FR-26, FR-31, FR-55. | FR-26, FR-31, FR-55 |
| SC-13 | WBS-13.2 | Technical activity (ER diagram, review and freeze); supports FR-59. | FR-59 |
| SC-13 | WBS-13.3 | Technical activity (Flyway conventions and migration review); supports FR-59. | FR-59 |
| SC-13 | WBS-13.4 | Technical activity (API conventions and OpenAPI skeleton); supports FR-46, FR-60. | FR-46, FR-60 |
| SC-13 | WBS-13.5 | As a traveler, I want a consistent, clear design so that the site is easy to use. | FR-58, NFR-07 |
| SC-13 | WBS-13.6 | As a traveler, I want every page to share one layout and navigation, on desktop and phone, so that I always know where I am. | FR-58 |
| SC-13 | WBS-14.1 | Technical activity (coordination, task board, decision log); no end-user story. | FR-61 |
| SC-13 | WBS-14.2 | Technical activity (compiling this report); no end-user story. | FR-61 |
| SC-13 | WBS-14.3 | Technical activity (Requirement Analysis Report); no end-user story. | FR-61 |
| SC-13 | WBS-14.4 | Technical activity (Software Design Report); no end-user story. | FR-61 |
| SC-13 | WBS-15.1 | As a team member, I want all modules to work end to end on the cloud deployment so that the release is safe. | FR-62 |
| SC-13 | WBS-15.2 | As a team member, I want a rehearsed final release and demo so that the product can be shown without surprises. | FR-62 |

### 3.3 Use Case Diagrams

One diagram shows the whole system; six more show the major functionalities. Names agree with Sections 2 and 3.4. A traveler can do everything a guest can do, so the guest's use cases are shown once for the guest.

#### 3.3.1 Whole-System Use Case Diagram

```mermaid
flowchart LR
    Guest[UT-01 Guest]
    Traveler[UT-02 Traveler]
    Admin[UT-03 Administrator]
    Team[UT-08 Team member]
    TravelAPI[UT-04 Public travel API]
    Gateway[UT-05 Payment gateway]
    Mail[UT-06 Email delivery provider]
    Sched[UT-07 Scheduler]

    subgraph System[Travel and Tourism Planning and Booking Platform]
        UC01([UC-01 Register account])
        UC02([UC-02 Log in and log out])
        UC03([UC-03 Reset password])
        UC04([UC-04 Manage profile])
        UC05([UC-05 Search and compare flights])
        UC06([UC-06 Search and compare hotels])
        UC07([UC-07 Browse travel packages])
        UC08([UC-08 Manage packages and offerings])
        UC09([UC-09 Plan itinerary])
        UC10([UC-10 Create booking])
        UC11([UC-11 Pay for booking])
        UC12([UC-12 View booking history])
        UC13([UC-13 Cancel booking and refund])
        UC14([UC-14 Retry failed refund])
        UC15([UC-15 Monitor users, bookings and statistics])
        UC16([UC-16 Moderate reviews])
        UC17([UC-17 Get recommendations])
        UC18([UC-18 Write review and rating])
        UC19([UC-19 Send email notification])
        UC20([UC-20 Update booking statuses])
        UC21([UC-21 Run and deploy platform])
        UC22([UC-22 Navigate application])
        UC23([UC-23 Verify release end to end])
    end

    Guest --> UC01
    Guest --> UC02
    Guest --> UC03
    Guest --> UC05
    Guest --> UC06
    Guest --> UC07
    Guest --> UC22
    Traveler --> UC04
    Traveler --> UC09
    Traveler --> UC10
    Traveler --> UC11
    Traveler --> UC12
    Traveler --> UC13
    Traveler --> UC17
    Traveler --> UC18
    Admin --> UC08
    Admin --> UC14
    Admin --> UC15
    Admin --> UC16
    Team --> UC21
    Team --> UC23
    UC05 --> TravelAPI
    UC06 --> TravelAPI
    UC11 --> Gateway
    UC13 --> Gateway
    UC14 --> Gateway
    UC19 --> Mail
    Sched --> UC20
    UC11 -.->|include| UC19
    UC13 -.->|include| UC19
    UC11 -.->|include| UC10
    UC23 -.->|include| UC21
```

**Whole-system diagram notes:** every planned feature (T-01 to T-15) is represented by at least one use case; the matrix in 3.4.1 shows the mapping. `UC-19` is included by payment and cancellation (and also by registration and password reset, shown in diagram 3.3.2) because these actions always trigger an email. Payment starts from an existing booking (`UC-10`). Traveler and administrator also use the guest use cases after login.

#### 3.3.2 Functionality-Specific Use Case Diagram — Accounts and authentication

```mermaid
flowchart LR
    Guest[UT-01 Guest]
    Traveler[UT-02 Traveler]
    Mail[UT-06 Email delivery provider]
    subgraph System[Accounts and authentication]
        UC01([UC-01 Register account])
        UC02([UC-02 Log in and log out])
        UC03([UC-03 Reset password])
        UC04([UC-04 Manage profile])
        UC19([UC-19 Send email notification])
    end
    Guest --> UC01
    Guest --> UC02
    Guest --> UC03
    Traveler --> UC04
    UC01 -.->|include| UC19
    UC03 -.->|include| UC19
    UC19 --> Mail
```

**Functionality covered:** T-01 / FR-01 to FR-06 / UC-01 to UC-04. **Notes:** the profile needs a logged-in user, so `UC-04` depends on `UC-02`.

#### 3.3.3 Functionality-Specific Use Case Diagram — Search, packages and recommendations

```mermaid
flowchart LR
    Guest[UT-01 Guest]
    Traveler[UT-02 Traveler]
    TravelAPI[UT-04 Public travel API]
    subgraph System[Search, packages and recommendations]
        UC05([UC-05 Search and compare flights])
        UC06([UC-06 Search and compare hotels])
        UC07([UC-07 Browse travel packages])
        UC17([UC-17 Get recommendations])
    end
    Guest --> UC05
    Guest --> UC06
    Guest --> UC07
    Traveler --> UC17
    UC05 --> TravelAPI
    UC06 --> TravelAPI
    UC17 -.->|extend hotel and package pages| UC06
    UC17 -.->|extend hotel and package pages| UC07
```

**Functionality covered:** T-02, T-03, T-04 (browse), T-09 / FR-07 to FR-17, FR-42 to FR-45 / UC-05 to UC-07, UC-17. **Notes:** the recommendation component extends the hotel and package pages; fallback data (FR-11) is an alternative flow of `UC-05` and `UC-06`.

#### 3.3.4 Functionality-Specific Use Case Diagram — Itinerary planner

```mermaid
flowchart LR
    Traveler[UT-02 Traveler]
    subgraph System[Itinerary planner]
        UC09([UC-09 Plan itinerary])
        Add([Attach flights, hotels and activities])
        Print([Print itinerary])
    end
    Traveler --> UC09
    UC09 -.->|include| Add
    Print -.->|extend| UC09
```

**Functionality covered:** T-05 / FR-19 to FR-23 / UC-09. **Notes:** printing is optional, so it extends the planning use case.

#### 3.3.5 Functionality-Specific Use Case Diagram — Booking, payment and email

```mermaid
flowchart LR
    Traveler[UT-02 Traveler]
    Admin[UT-03 Administrator]
    Gateway[UT-05 Payment gateway]
    Mail[UT-06 Email delivery provider]
    Sched[UT-07 Scheduler]
    subgraph System[Booking, payment and email]
        UC10([UC-10 Create booking])
        UC11([UC-11 Pay for booking])
        UC12([UC-12 View booking history])
        UC13([UC-13 Cancel booking and refund])
        UC14([UC-14 Retry failed refund])
        UC19([UC-19 Send email notification])
        UC20([UC-20 Update booking statuses])
    end
    Traveler --> UC10
    Traveler --> UC11
    Traveler --> UC12
    Traveler --> UC13
    Admin --> UC14
    Sched --> UC20
    UC11 -.->|include| UC10
    UC11 -.->|include| UC19
    UC13 -.->|include| UC19
    UC11 --> Gateway
    UC13 --> Gateway
    UC14 --> Gateway
    UC19 --> Mail
```

**Functionality covered:** T-06, T-07, T-11 / FR-24 to FR-35, FR-51 to FR-54 / UC-10 to UC-14, UC-19, UC-20.

#### 3.3.6 Functionality-Specific Use Case Diagram — Administration and reviews

```mermaid
flowchart LR
    Admin[UT-03 Administrator]
    Traveler[UT-02 Traveler]
    subgraph System[Administration and reviews]
        UC08([UC-08 Manage packages and offerings])
        UC15([UC-15 Monitor users, bookings and statistics])
        UC16([UC-16 Moderate reviews])
        UC18([UC-18 Write review and rating])
    end
    Admin --> UC08
    Admin --> UC15
    Admin --> UC16
    Traveler --> UC18
```

**Functionality covered:** T-04 (admin), T-08, T-12 / FR-18, FR-36 to FR-41, FR-55 to FR-57 / UC-08, UC-15, UC-16, UC-18. **Notes:** `UC-16` acts on reviews created by `UC-18`, but it is an independent goal of the administrator, so no include or extend relationship is drawn.

#### 3.3.7 Functionality-Specific Use Case Diagram — Platform, deployment and release

```mermaid
flowchart LR
    Team[UT-08 Team member]
    Guest[UT-01 Guest]
    subgraph System[Platform, deployment and release]
        UC21([UC-21 Run and deploy platform])
        UC22([UC-22 Navigate application])
        UC23([UC-23 Verify release end to end])
    end
    Team --> UC21
    Team --> UC23
    Guest --> UC22
    UC23 -.->|include| UC21
```

**Functionality covered:** T-10, T-13, T-14, T-15 / FR-46 to FR-50, FR-58 to FR-62 / UC-21 to UC-23.

### 3.4 Use Cases

#### 3.4.1 Use Case Coverage Matrix

| Project Plan task | Functional requirements | Use cases | Scenarios |
|---|---|---|---|
| T-01 Accounts, authentication, authorization | FR-01 to FR-06 | UC-01, UC-02, UC-03, UC-04 | SC-01, SC-02 |
| T-02 Flight search and price comparison | FR-07 to FR-11 | UC-05 | SC-03 |
| T-03 Hotel search and price comparison | FR-11 to FR-15 | UC-06 | SC-03, SC-04 |
| T-04 Travel packages | FR-16 to FR-18 | UC-07, UC-08 | SC-05, SC-06 |
| T-05 Itinerary planner | FR-19 to FR-23 | UC-09 | SC-07 |
| T-06 Booking management | FR-24 to FR-29 | UC-10, UC-12, UC-13, UC-20 | SC-08, SC-09, SC-12 |
| T-07 Online payment (sandbox) | FR-30 to FR-35 | UC-11, UC-13, UC-14 | SC-08, SC-09 |
| T-08 Admin dashboard and content management | FR-35 to FR-41 | UC-08, UC-14, UC-15, UC-16 | SC-06, SC-09, SC-10 |
| T-09 Recommendation feature | FR-42 to FR-45 | UC-17 | SC-04, SC-11 |
| T-10 REST API, cloud deployment, CI/CD | FR-46 to FR-50 | UC-21 | SC-13 |
| T-11 Email notifications | FR-51 to FR-54 | UC-19 (also UC-01, UC-03, UC-11, UC-13) | SC-01, SC-02, SC-08, SC-09 |
| T-12 Reviews and ratings | FR-40, FR-55 to FR-57 | UC-16, UC-18 | SC-04, SC-05, SC-10, SC-12 |
| T-13 Project foundation and shared contracts | FR-58 to FR-60 | UC-22, UC-23 | SC-13 |
| T-14 Project management and documentation | FR-61 | UC-23 | SC-13 |
| T-15 Integration, testing, release | FR-62 | UC-23 | SC-13 |

All 15 tasks and all 62 functional requirements are covered by at least one use case. Tasks T-13 to T-15 are project and platform activities; their use cases describe how the team members use or verify the result.

#### 3.4.2 UC-01 — Register account

| Field | Description |
|---|---|
| **Use case ID / name** | UC-01 — Register account |
| **Goal** | A guest creates an account to use traveler features. |
| **Actor(s)** | UT-01 Guest; UT-06 Email delivery provider (secondary) |
| **Related task / requirements** | T-01 / FR-01, FR-51 |

**Pre-condition(s):** the guest is not logged in and the registration page is reachable.

**Main success flow:**

1. **Actor:** opens the registration page.
2. **System:** shows the form (email, password, name).
3. **Actor:** fills in the form and submits it.
4. **System:** validates the input and checks that the email is not yet used.
5. **System:** creates a `USER` account, active immediately, with the password stored as a salted hash.
6. **System:** triggers the `REGISTRATION` email (UC-19) and confirms the registration.

**Alternative flows:**

- **A1 — Guest already has an account (step 2):** the guest selects login and the flow continues with UC-02.

**Exception / error flows:**

- **E1 — Invalid input (step 4):** the system shows field errors and returns to step 3; no account is created.
- **E2 — Email already registered (step 4):** the system shows a message and creates no account.
- **E3 — Email delivery fails (step 6):** the account stays created; the email notification gets status `FAILED`.

**Post-condition(s):** an account with role `USER` exists and the `REGISTRATION` email is recorded as `SENT` or `FAILED`.

#### 3.4.3 UC-02 — Log in and log out

| Field | Description |
|---|---|
| **Use case ID / name** | UC-02 — Log in and log out |
| **Goal** | A registered user proves who they are, uses protected features, and ends the session. |
| **Actor(s)** | UT-01 Guest (becomes UT-02 or UT-03 after login) |
| **Related task / requirements** | T-01 / FR-02, FR-03, FR-06 |

**Pre-condition(s):** the user has an account.

**Main success flow:**

1. **Actor:** opens the login page and enters email and password.
2. **System:** verifies the credentials.
3. **System:** issues a signed JWT and opens the pages allowed for the user's role (`USER` or `ADMIN`).
4. **Actor:** uses the application, then selects logout.
5. **System:** ends the session and shows the login page.

**Alternative flows:**

- **A1 — Protected page opened without login (before step 1):** the system redirects to login and returns to the requested page after step 3.

**Exception / error flows:**

- **E1 — Wrong credentials (step 2):** the system returns 401 with a message and issues no token.
- **E2 — Token invalid or expired (step 4):** the protected request fails with 401 and the user is sent to login.
- **E3 — Wrong role (step 4):** a `USER` who opens an admin page or endpoint gets 403.

**Post-condition(s):** after login the user has a valid token; after logout no protected page or endpoint is available.

#### 3.4.4 UC-03 — Reset password

| Field | Description |
|---|---|
| **Use case ID / name** | UC-03 — Reset password |
| **Goal** | A user who forgot the password sets a new one. |
| **Actor(s)** | UT-01 Guest; UT-06 Email delivery provider (secondary) |
| **Related task / requirements** | T-01 / FR-04, FR-51 |

**Pre-condition(s):** the user has an account and can read the email at the registered address.

**Main success flow:**

1. **Actor:** selects 'forgot password' and enters the email address.
2. **System:** sends a `PASSWORD_RESET` email with a reset link (UC-19) and shows a confirmation.
3. **Actor:** opens the link and enters a new password.
4. **System:** checks the link and the password, stores the new salted hash and confirms.
5. **Actor:** logs in with the new password (UC-02).

**Alternative flows:**

- **A1 — Email not registered (step 2):** the system shows the same confirmation without sending an email, so accounts cannot be probed.

**Exception / error flows:**

- **E1 — Link invalid or expired (step 4):** the system rejects it and offers a new request.
- **E2 — Invalid new password (step 4):** the system shows errors and asks again.

**Post-condition(s):** the old password no longer works and the new one does.

#### 3.4.5 UC-04 — Manage profile

| Field | Description |
|---|---|
| **Use case ID / name** | UC-04 — Manage profile |
| **Goal** | A logged-in user views and edits their own profile data. |
| **Actor(s)** | UT-02 Traveler (also UT-03 Administrator) |
| **Related task / requirements** | T-01 / FR-05 |

**Pre-condition(s):** the user is logged in (UC-02).

**Main success flow:**

1. **Actor:** opens the profile page.
2. **System:** shows the user's own profile data.
3. **Actor:** edits fields and saves.
4. **System:** validates and stores the changes.
5. **System:** confirms and shows the updated data.

**Alternative flows:**

- **A1 — Actor discards the changes (step 3):** nothing is stored and the old data stays.

**Exception / error flows:**

- **E1 — Invalid input (step 4):** the system shows field errors and keeps the old data.
- **E2 — Session expired (step 3 or 4):** the user is sent to login (UC-02); unsaved changes are lost.

**Post-condition(s):** the profile shows the saved data; no other user's profile was changed.

#### 3.4.6 UC-05 — Search and compare flights

| Field | Description |
|---|---|
| **Use case ID / name** | UC-05 — Search and compare flights |
| **Goal** | A visitor finds and compares flight offers for a route and date. |
| **Actor(s)** | UT-01 Guest or UT-02 Traveler; UT-04 Public travel API (secondary) |
| **Related task / requirements** | T-02 / FR-07 to FR-11, NFR-05, NFR-06, NFR-08 |

**Pre-condition(s):** the flight search page is reachable; login is not required.

**Main success flow:**

1. **Actor:** enters origin, destination and date.
2. **System:** checks its short-time cache; if there is no cached result, asks the travel API through the single client class.
3. **System:** lists the flight offers.
4. **Actor:** filters (airline, price range, departure time) and sorts (price, duration, departure time).
5. **System:** updates the list.
6. **Actor:** opens the price comparison across airlines and a flight's detail view.
7. **Actor:** selects a flight to book (UC-10) or add to a trip (UC-09).

**Alternative flows:**

- **A1 — Cached result (step 2):** the system shows cached offers without calling the travel API.
- **A2 — No offers (step 3):** the system shows an empty state with a hint to change the search.
- **A3 — Guest selects a flight to book (step 7):** the system asks for login (UC-02) and returns to the flight.

**Exception / error flows:**

- **E1 — Travel API unavailable or rate-limited (step 2):** the system shows the agreed fallback data and a clear message.
- **E2 — Invalid input (step 1), for example a past date or identical origin and destination:** the system shows a validation message and does not search.

**Post-condition(s):** offers are shown; nothing is stored unless the user continues to UC-09 or UC-10.

#### 3.4.7 UC-06 — Search and compare hotels

| Field | Description |
|---|---|
| **Use case ID / name** | UC-06 — Search and compare hotels |
| **Goal** | A visitor finds and compares hotels for a city and dates. |
| **Actor(s)** | UT-01 Guest or UT-02 Traveler; UT-04 Public travel API (secondary) |
| **Related task / requirements** | T-03 / FR-11 to FR-15, FR-45, FR-57 |

**Pre-condition(s):** the hotel search page is reachable; login is not required.

**Main success flow:**

1. **Actor:** enters city and stay dates.
2. **System:** asks the travel API through the client (or its cache) and lists hotel offers.
3. **Actor:** filters by price, rating and amenities, and sorts the list.
4. **System:** updates the list.
5. **Actor:** compares prices of several hotels.
6. **Actor:** opens a hotel.
7. **System:** shows details, room options with prices, the average rating, reviews and the recommended-for-you component.
8. **Actor:** selects a room option to book (UC-10) or a hotel to add to a trip (UC-09).

**Alternative flows:**

- **A1 — No hotels match (step 4):** the system shows an empty state and suggests removing a filter.
- **A2 — Guest selects a room (step 8):** the system asks for login (UC-02) and returns.

**Exception / error flows:**

- **E1 — Travel API unavailable (step 2):** fallback data and a clear message are shown.
- **E2 — Invalid dates (step 1):** a validation message is shown and no search is made.

**Post-condition(s):** hotels are shown; a hotel record is stored only when a booking, review or package link first uses the hotel.

#### 3.4.8 UC-07 — Browse travel packages

| Field | Description |
|---|---|
| **Use case ID / name** | UC-07 — Browse travel packages |
| **Goal** | A visitor finds a ready-made package for a destination. |
| **Actor(s)** | UT-01 Guest or UT-02 Traveler |
| **Related task / requirements** | T-04 / FR-16, FR-17, FR-57 |

**Pre-condition(s):** at least one package exists.

**Main success flow:**

1. **Actor:** opens the package list.
2. **System:** shows the packages.
3. **Actor:** searches by destination or keyword.
4. **System:** shows the matching packages.
5. **Actor:** opens a package.
6. **System:** shows its flights, hotels, activities, price, average rating, reviews and recommendations.
7. **Actor:** selects the package to book (UC-10).

**Alternative flows:**

- **A1 — No match (step 4):** the system shows an empty state.
- **A2 — Guest selects to book (step 7):** the system asks for login (UC-02) and returns.

**Exception / error flows:**

- **E1 — Package was deleted by an admin (step 5):** the system shows a 'not found' message and returns to the list.

**Post-condition(s):** the package list or detail is shown; nothing is changed.

#### 3.4.9 UC-08 — Manage packages and offerings

| Field | Description |
|---|---|
| **Use case ID / name** | UC-08 — Manage packages and offerings |
| **Goal** | An administrator keeps packages and locally managed offerings (activity catalog) up to date. |
| **Actor(s)** | UT-03 Administrator |
| **Related task / requirements** | T-04, T-08 / FR-18, FR-36, FR-39 |

**Pre-condition(s):** the user is logged in with role `ADMIN`.

**Main success flow:**

1. **Actor:** opens the admin package page.
2. **System:** lists the packages.
3. **Actor:** chooses create, edit or delete and enters or confirms the data.
4. **System:** validates and saves the change.
5. **System:** shows the updated list; the public package pages show the change.

**Alternative flows:**

- **A1 — Activity catalog (step 1):** the administrator opens the activity catalog and adds, edits or deletes an activity with the same steps 3 to 5.
- **A2 — Deleting a package that has bookings (step 3):** the package is no longer offered; existing bookings keep their price snapshot.

**Exception / error flows:**

- **E1 — Invalid data (step 4):** the system shows field errors and saves nothing.
- **E2 — Non-admin request:** the system answers 403 and changes nothing.

**Post-condition(s):** the stored packages and activities match the administrator's change.

#### 3.4.10 UC-09 — Plan itinerary

| Field | Description |
|---|---|
| **Use case ID / name** | UC-09 — Plan itinerary |
| **Goal** | A traveler builds and prints a day-by-day plan for a trip. |
| **Actor(s)** | UT-02 Traveler |
| **Related task / requirements** | T-05 / FR-19 to FR-23 |

**Pre-condition(s):** the traveler is logged in.

**Main success flow:**

1. **Actor:** creates a trip with a name, destination, start date and end date.
2. **System:** stores the trip for this user and creates its days.
3. **Actor:** selects a day and attaches a flight, a hotel or an activity (or adds a free-text item).
4. **System:** stores the item on that day.
5. **Actor:** reorders items and views the day-by-day plan.
6. **Actor:** opens the print view.
7. **System:** shows a printable plan of all days and items.

**Alternative flows:**

- **A1 — Edit or delete a trip (step 5):** the system updates or removes the trip with its days and items.
- **A2 — Remove an item (step 5):** the system removes it from the day.

**Exception / error flows:**

- **E1 — Dates invalid (step 1), for example the end before the start:** the system shows an error and creates no trip.
- **E2 — Another user's trip requested (any step):** the system refuses the request.

**Post-condition(s):** the trip, its days and items are stored and visible only to its owner.

#### 3.4.11 UC-10 — Create booking

| Field | Description |
|---|---|
| **Use case ID / name** | UC-10 — Create booking |
| **Goal** | A traveler reserves a flight, a hotel or a package in the system. |
| **Actor(s)** | UT-02 Traveler |
| **Related task / requirements** | T-06 / FR-24, FR-25, FR-26 |

**Pre-condition(s):** the traveler is logged in and has selected a flight, hotel (room option) or package.

**Main success flow:**

1. **Actor:** selects 'Book'.
2. **System:** resolves the applicable server-side price, creates a booking with exactly one item, stores the price and key details as a snapshot, stores a hotel record if needed, and sets `PENDING_PAYMENT`.
3. **System:** shows the booking summary.
4. **Actor:** reviews the summary and continues to payment (UC-11).

**Alternative flows:**

- **A1 — Actor leaves the summary (step 4):** the booking stays in My Bookings and can be paid until its deadline; by default the window is one hour and can be shorter for a flight with an earlier future expiry.
- **A2 — Actor cancels from the summary (step 4):** the flow continues with UC-13.
- **A3 — Shown flight or room price is no longer available in server memory (step 2):** the system fetches a current provider offer and may store a different amount in the booking, while requiring the same currency.

**Exception / error flows:**

- **E1 — Offer cannot be retrieved at booking time (step 2):** no booking is created and the system shows a message.
- **E2 — Not logged in (step 1):** the system asks for login (UC-02) first.
- **E3 — Available offer uses another currency (step 2):** the booking is refused and the traveler is asked to search again.

**Post-condition(s):** a booking in `PENDING_PAYMENT` exists with its price snapshot.

#### 3.4.12 UC-11 — Pay for booking

| Field | Description |
|---|---|
| **Use case ID / name** | UC-11 — Pay for booking |
| **Goal** | A traveler pays a booking safely and receives a receipt. |
| **Actor(s)** | UT-02 Traveler; UT-05 Payment gateway; UT-06 Email delivery provider (secondary) |
| **Related task / requirements** | T-07, T-11 / FR-30 to FR-33, FR-52 |

**Pre-condition(s):** the booking belongs to the traveler and has status `PENDING_PAYMENT`.

**Main success flow:**

1. **Actor:** selects 'Pay'.
2. **System:** creates a payment with status `PENDING` and redirects to the gateway's hosted checkout (sandbox).
3. **Actor:** enters test card details at the gateway; card data never reaches our servers.
4. **Gateway:** processes the payment and calls the webhook.
5. **System:** verifies the webhook, sets the payment `SUCCEEDED` and the booking `CONFIRMED`.
6. **System:** sends `BOOKING_CONFIRMATION` and `PAYMENT_RECEIPT` emails (UC-19).
7. **System:** shows the receipt to the traveler.

**Alternative flows:**

- **A1 — Traveler closes the checkout (step 3):** payment stays `PENDING`, the booking stays `PENDING_PAYMENT`, and the traveler can pay again.
- **A2 — Webhook arrives before the traveler returns (step 5):** the page shows the confirmed booking after reload.

**Exception / error flows:**

- **E1 — Payment fails (step 4):** payment becomes `FAILED`, the booking stays `PENDING_PAYMENT`, a message is shown, and a new attempt creates a new payment record.
- **E2 — Webhook is repeated (step 5):** the system ignores the repeat and keeps the result.
- **E3 — Booking expired (step 1):** no payment is started and the system shows a message.

**Post-condition(s):** on success the booking is `CONFIRMED`, the payment is `SUCCEEDED`, and the receipt and emails exist.

#### 3.4.13 UC-12 — View booking history

| Field | Description |
|---|---|
| **Use case ID / name** | UC-12 — View booking history |
| **Goal** | A traveler sees all own bookings and their statuses. |
| **Actor(s)** | UT-02 Traveler |
| **Related task / requirements** | T-06 / FR-28 |

**Pre-condition(s):** the traveler is logged in.

**Main success flow:**

1. **Actor:** opens My Bookings.
2. **System:** lists the traveler's own bookings with item, price and status.
3. **Actor:** opens one booking.
4. **System:** shows the summary and, if paid, the receipt, with the actions that its status allows (pay or cancel).

**Alternative flows:**

- **A1 — No bookings (step 2):** the system shows an empty state.

**Exception / error flows:**

- **E1 — Another user's booking requested (step 3):** the system refuses the request.

**Post-condition(s):** nothing is changed.

#### 3.4.14 UC-13 — Cancel booking and refund

| Field | Description |
|---|---|
| **Use case ID / name** | UC-13 — Cancel booking and refund |
| **Goal** | A traveler ends a booking and, if it was paid, gets the money back. |
| **Actor(s)** | UT-02 Traveler; UT-05 Payment gateway; UT-06 Email delivery provider (secondary) |
| **Related task / requirements** | T-06, T-07, T-11 / FR-29, FR-34, FR-53 |

**Pre-condition(s):** the booking belongs to the traveler and has status `PENDING_PAYMENT` or `CONFIRMED`.

**Main success flow:**

1. **Actor:** opens the booking in My Bookings and selects 'Cancel', then confirms.
2. **System:** sets the booking to `CANCELLED`.
3. **System:** sets the payment to `REFUND_PENDING` and requests the refund from the gateway.
4. **Gateway:** returns the refund result to the refund service.
5. **System:** sets the payment to `REFUNDED`, sends the `CANCELLATION` and `REFUND` emails (UC-19) and shows the result.

**Alternative flows:**

- **A1 — Booking not paid (step 2):** the booking becomes `CANCELLED`, no refund is requested, and only the `CANCELLATION` email is sent.
- **A2 — Traveler does not confirm (step 1):** nothing changes.
- **A3 — Administrator cancellation:** an administrator can cancel an eligible booking; the paid amount is requested in full rather than using the traveler's policy.

**Exception / error flows:**

- **E1 — Gateway rejects or fails the refund (step 4):** the payment becomes `REFUND_FAILED`, the failure is logged, the booking stays `CANCELLED`, and an administrator retries it (UC-14).
- **E2 — Booking is `COMPLETED`, `CANCELLED` or `EXPIRED` (step 1):** the system refuses the cancellation.
- **E3 — Cancellation disallowed by terms:** the system refuses the cancellation.

**Post-condition(s):** the booking is `CANCELLED`; when a refund is due its result is recorded. A policy can permit cancellation with no refundable amount.

#### 3.4.15 UC-14 — Retry failed refund

| Field | Description |
|---|---|
| **Use case ID / name** | UC-14 — Retry failed refund |
| **Goal** | An administrator makes sure a traveler's money is returned after a failed refund. |
| **Actor(s)** | UT-03 Administrator; UT-05 Payment gateway |
| **Related task / requirements** | T-07, T-08 / FR-35 |

**Pre-condition(s):** the administrator is logged in and a payment has status `REFUND_FAILED`.

**Main success flow:**

1. **Actor:** opens the list of bookings and payments and selects one with `REFUND_FAILED`.
2. **Actor:** selects 'Retry refund'.
3. **System:** sets the payment to `REFUND_PENDING` and requests the refund from the gateway.
4. **Gateway:** returns the refund result.
5. **System:** sets the payment to `REFUNDED` and sends the `REFUND` email (UC-19).

**Alternative flows:**

- **A1 — No failed refunds (step 1):** the system shows an empty state.

**Exception / error flows:**

- **E1 — Refund fails again (step 4):** the payment returns to `REFUND_FAILED` and the failure is logged; the booking stays `CANCELLED`.
- **E2 — Non-admin request:** the system answers 403.

**Post-condition(s):** the payment is `REFUNDED`, or `REFUND_FAILED` until the next retry.

#### 3.4.16 UC-15 — Monitor users, bookings and statistics

| Field | Description |
|---|---|
| **Use case ID / name** | UC-15 — Monitor users, bookings and statistics |
| **Goal** | An administrator oversees the platform activity and revenue. |
| **Actor(s)** | UT-03 Administrator |
| **Related task / requirements** | T-08 / FR-36, FR-37, FR-38, FR-41 |

**Pre-condition(s):** the user is logged in with role `ADMIN`.

**Main success flow:**

1. **Actor:** opens the admin dashboard.
2. **System:** shows statistics charts for users, bookings and revenue.
3. **Actor:** opens the user list.
4. **System:** lists all registered users.
5. **Actor:** opens the booking list.
6. **System:** lists and searches bookings; the administrator can cancel or complete eligible ones.

**Alternative flows:**

- **A1 — No data yet (step 2):** the charts show an empty state with zero values.
- **A2 — Manage an account (step 3):** the admin searches, deactivates or reactivates a user, or deletes an eligible non-admin user. Finished bookings remain detached.

**Exception / error flows:**

- **E1 — Non-admin or guest opens an admin page (step 1):** the system refuses (403 or login).
- **E2 — Deletion is blocked:** the target is an admin or has a pending-payment or confirmed booking.

**Post-condition(s):** no booking was cancelled; account changes occur only if selected by the admin.

#### 3.4.17 UC-16 — Moderate reviews

| Field | Description |
|---|---|
| **Use case ID / name** | UC-16 — Moderate reviews |
| **Goal** | An administrator removes an inappropriate review. |
| **Actor(s)** | UT-03 Administrator |
| **Related task / requirements** | T-08, T-12 / FR-40 |

**Pre-condition(s):** the administrator is logged in and a review with status `PUBLISHED` exists.

**Main success flow:**

1. **Actor:** opens a hotel or package page, or the admin review list, and selects a review.
2. **Actor:** selects 'Delete' and confirms.
3. **System:** sets the review to `DELETED`.
4. **System:** removes it from all pages and recalculates the average rating without it.

**Alternative flows:**

- **A1 — Administrator cancels (step 2):** the review stays `PUBLISHED`.

**Exception / error flows:**

- **E1 — Review already deleted (step 2):** the system shows that it no longer exists; a deleted review is never restored.
- **E2 — Non-admin request:** the system answers 403.

**Post-condition(s):** the review is `DELETED`, hidden, and not counted; the author cannot write a new review for the same hotel or package.

#### 3.4.18 UC-17 — Get recommendations

| Field | Description |
|---|---|
| **Use case ID / name** | UC-17 — Get recommendations |
| **Goal** | A traveler sees hotels and packages that match their taste. |
| **Actor(s)** | UT-02 Traveler |
| **Related task / requirements** | T-09 / FR-42, FR-43, FR-44, FR-45 |

**Pre-condition(s):** the traveler is logged in.

**Main success flow:**

1. **Actor:** stores preferences: budget level (1 to 5), travel style, preferred cities and amenities.
2. **System:** saves the preferences.
3. **Actor:** opens a hotel or package page.
4. **System:** builds the feature vector of the user from preferences and booking history, compares it with item vectors by cosine similarity, and ranks the items.
5. **System:** shows the best matches in the recommended-for-you component.

**Alternative flows:**

- **A1 — No history and no preferences (step 4):** the system shows the fallback: popular or top-rated items.
- **A2 — Preferences changed (step 1):** the next page view shows the new ranking.

**Exception / error flows:**

- **E1 — Invalid preference value, for example budget level 7 (step 1):** the system rejects it and keeps the old value.
- **E2 — Fewer items than the list size (step 5):** the system shows what exists.

**Post-condition(s):** the component shows a deterministic list; the same data gives the same ranking.

#### 3.4.19 UC-18 — Write review and rating

| Field | Description |
|---|---|
| **Use case ID / name** | UC-18 — Write review and rating |
| **Goal** | A traveler shares their experience of a hotel or package they booked. |
| **Actor(s)** | UT-02 Traveler |
| **Related task / requirements** | T-12 / FR-55, FR-56, FR-57 |

**Pre-condition(s):** the traveler is logged in and has a booking with status `COMPLETED` for the hotel or package.

**Main success flow:**

1. **Actor:** opens the hotel or package page and selects 'Write a review'.
2. **System:** shows the review form.
3. **Actor:** enters a comment and a rating from 1 to 5, then submits.
4. **System:** checks the review rules and stores the review as `PUBLISHED`.
5. **System:** shows the review on the page and updates the average rating.

**Alternative flows:**

- **A1 — Hotel is part of a booked package (step 1):** the review is written for the package, not for the hotel.

**Exception / error flows:**

- **E1 — No `COMPLETED` booking (step 1):** the form is not offered and a request is refused.
- **E2 — Already reviewed (step 4):** one review per user per hotel or package and one per booking; a deleted review still counts, so the system refuses.
- **E3 — Rating outside 1 to 5 (step 4):** the system shows an error.

**Post-condition(s):** a `PUBLISHED` review exists and the average rating includes it.

#### 3.4.20 UC-19 — Send email notification

| Field | Description |
|---|---|
| **Use case ID / name** | UC-19 — Send email notification |
| **Goal** | The system informs the user in writing about account and booking events. |
| **Actor(s)** | UT-06 Email delivery provider (Mailpit in development and tests); triggered by UC-01, UC-03, UC-11, UC-13, UC-14 |
| **Related task / requirements** | T-11 / FR-51, FR-52, FR-53, FR-54 |

**Pre-condition(s):** a triggering event happened; the recipient has an email address.

**Main success flow:**

1. **System:** selects the email type: `REGISTRATION`, `PASSWORD_RESET`, `BOOKING_CONFIRMATION`, `PAYMENT_RECEIPT`, `CANCELLATION` or `REFUND`.
2. **System:** fills the template and stores an email notification with status `QUEUED`.
3. **System:** sends the email to the provider (Mailpit in tests).
4. **System:** sets the notification status to `SENT`.

**Alternative flows:**

- **A1 — Development or test environment (step 3):** the email goes to Mailpit instead of the provider.

**Exception / error flows:**

- **E1 — Provider rejects or is unreachable (step 3):** the status becomes `FAILED`; the triggering action (for example a payment) is not undone.
- **E2 — Provider not yet verified (risk R-05):** the emails are shown in Mailpit for the demo.

**Post-condition(s):** one email notification record exists with the final status `SENT` or `FAILED`.

#### 3.4.21 UC-20 — Update booking statuses

| Field | Description |
|---|---|
| **Use case ID / name** | UC-20 — Update booking statuses |
| **Goal** | The system keeps booking statuses correct over time. |
| **Actor(s)** | UT-07 Scheduler |
| **Related task / requirements** | T-06 / FR-26, FR-27 |

**Pre-condition(s):** bookings exist.

**Main success flow:**

1. **Scheduler:** starts the periodic check.
2. **System:** finds bookings in `PENDING_PAYMENT` whose expiry time has passed and sets them to `EXPIRED`.
3. **System:** finds bookings in `CONFIRMED` whose service date has passed and sets them to `COMPLETED`.
4. **System:** records the changes; reviews become possible for `COMPLETED` bookings (UC-18).

**Alternative flows:**

- **A1 — Nothing to change (step 2 or 3):** the check ends without changes.

**Exception / error flows:**

- **E1 — Booking already in a final state:** the system skips it; final states never change.
- **E2 — Check fails midway:** the next run repeats it; the rules are idempotent.

**Post-condition(s):** every booking has a status that matches the allowed transitions.

#### 3.4.22 UC-21 — Run and deploy platform

| Field | Description |
|---|---|
| **Use case ID / name** | UC-21 — Run and deploy platform |
| **Goal** | A team member runs the system locally and deploys both services independently. |
| **Actor(s)** | UT-08 Team member |
| **Related task / requirements** | T-10 / FR-46 to FR-50, NFR-04, NFR-10, NFR-12 |

**Pre-condition(s):** the member has the repository, Docker, and (for deployment) cloud access.

**Main success flow:**

1. **Actor:** follows the README and runs `docker compose up`.
2. **System:** starts PostgreSQL and Mailpit, plus the backend when the full-stack profile is selected; the health endpoint and the Swagger page respond.
3. **Actor:** opens a pull request.
4. **System:** runs the backend or frontend CI workflow and reports the result.
5. **Actor:** merges; the matching pipeline deploys only that service to the cloud.
6. **System:** runs the scheduled database backup to cloud storage.
7. **Actor:** restores a backup on a clean database and checks the data.

**Alternative flows:**

- **A1 — Frontend-only change (step 5):** only the frontend is redeployed and the backend keeps running.
- **A2 — Backend-only change (step 5):** only the backend is redeployed; database data remains intact.

**Exception / error flows:**

- **E1 — CI fails (step 4):** the merge is blocked until the tests pass.
- **E2 — Cloud credits unavailable (risk R-02):** the team uses the contingency plan of the Project Plan.
- **E3 — Restore fails (step 7):** the member fixes the backup job and repeats the test.

**Post-condition(s):** both services are reachable by public URL and the data survived the backend redeployment.

#### 3.4.23 UC-22 — Navigate application

| Field | Description |
|---|---|
| **Use case ID / name** | UC-22 — Navigate application |
| **Goal** | Any user moves through all pages with one consistent layout, on desktop and phone. |
| **Actor(s)** | UT-01 Guest, UT-02 Traveler, UT-03 Administrator |
| **Related task / requirements** | T-13 / FR-58, NFR-07 |

**Pre-condition(s):** the frontend is deployed and reachable.

**Main success flow:**

1. **Actor:** opens the application on a desktop or phone-size screen.
2. **System:** shows the shared layout with navigation that fits the user's role.
3. **Actor:** selects a navigation entry.
4. **System:** shows the page in the same layout and theme, calling the backend through the shared API wrapper.

**Alternative flows:**

- **A1 — Protected page without login (step 3):** the system redirects to login (UC-02).

**Exception / error flows:**

- **E1 — Backend call fails (step 4):** the page shows a clear error state instead of a blank page.
- **E2 — Unknown address (step 3):** the system shows a 'not found' page with a link home.

**Post-condition(s):** the user is on a page of the same look and feel.

#### 3.4.24 UC-23 — Verify release end to end

| Field | Description |
|---|---|
| **Use case ID / name** | UC-23 — Verify release end to end |
| **Goal** | The team proves that all modules work together on the cloud deployment and that the project can be handed over. |
| **Actor(s)** | UT-08 Team member |
| **Related task / requirements** | T-13, T-14, T-15 / FR-59, FR-60, FR-61, FR-62 |

**Pre-condition(s):** all module activities are finished and the integration environment is deployed (UC-21).

**Main success flow:**

1. **Actor:** builds a clean database from the Flyway migrations only.
2. **System:** creates the schema from the PostgreSQL migrations; the team compares it with ER v1.5 and reviews the documented logical references.
3. **Actor:** checks the OpenAPI file against the implemented endpoints and the API conventions.
4. **Actor:** runs the traveler flow (register, search, plan, book, pay, cancel, review) and the admin flow (manage, monitor, moderate) in the browser.
5. **System:** completes every flow against the deployed backend.
6. **Actor:** records the test cases and results in the Software Test Report and rehearses the demo.

**Alternative flows:**

- **A1 — A new team member follows only the README (step 3):** the system must run locally without other help (FR-61).

**Exception / error flows:**

- **E1 — A flow fails (step 5):** the owner of the module fixes the bug; the team repeats the flow within the buffer of the plan.
- **E2 — Migration does not build a clean database (step 2):** a new migration is added; old migrations are never edited.

**Post-condition(s):** all flows pass on the deployment, the documents are consistent, and the release is ready for the demo.

---

## 4. Traceability Check

- Every task T-01 to T-15 has at least one functional requirement, one scenario and one use case (matrix in 3.4.1).
- Every functional requirement FR-01 to FR-62 appears in at least one use case; non-functional requirements are checked by the verification column in 2.2 and are referenced where they apply.
- All 38 WBS activities of Project Plan v1.1 have a user story or a short statement why none is needed (3.2).
- IDs for tasks, deliverables and WBS activities follow Project Plan v1.1; the differences from v1.0 are listed in the Document Changelog.
- Terms, roles and status values follow Glossary v1.4; out-of-scope items are not specified.
