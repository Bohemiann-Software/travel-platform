# Sprint Review — speaker notes and demo script

**Date:** 2026-11-30 · **Deck:** `sprint-review-2026-11-30.html` (open in any browser, arrow keys to
navigate, `Ctrl+P` prints one slide per page) · **Compiled by:** İnci Ganbarlı

---

## 1. Suggested running order (12 minutes plus questions)

| Time | Slides | Speaker | Content |
| :-- | :-- | :-- | :-- |
| 0:00–1:00 | 1–2 | Murat (project manager) | Team, product in one sentence, architecture in one line |
| 1:00–2:30 | 3–4 | Murat | Progress numbers, the frozen contracts and why they came first |
| 2:30–4:00 | 5 | Murat | Backend skeleton, authentication, containers, CI |
| 4:00–5:00 | 6 | Berkay | Amadeus shutdown, Duffel and LiteAPI, measured limits, provider interfaces |
| 5:00–6:00 | 7 | Anıl | Booking state machine, price snapshot, scheduler, test-first evidence |
| 6:00–8:30 | 8–11 | **İnci** | UI design, frontend shell and why it unblocked eight activities, hotel search on live data, design report |
| 8:30–9:15 | 4 (glossary row), plus a word on requirements | Cumali | Glossary, requirements specification, packages and itinerary next |
| 9:15–9:45 | 4 (ER row) | Deniz | ER diagram, migration rules, admin and recommendation next |
| 9:45–11:30 | 12 | Murat + İnci | Live demo (backend, hotel search, then frontend) |
| 11:30–12:00 | 13–16 | Murat | Process, risks, plan, summary |

If the slot is shorter: slides 1, 3, 4, 10, 12, 14, 15 are the minimum story.

---

## 2. İnci's part, word for word (slides 8 to 11)

**Slide 8 — UI design.**
"My first job was the shared interface language. The UI design document has wireframes for all
fourteen main pages, an approved theme with colour, type and spacing tokens, and a component list
with an owner per component. The important part is not that it looks nice: it is that it removes
decisions from five other people. For example, a booking status has exactly one colour and one label
across the whole platform, taken from the glossary, so the booking page, my bookings and the admin
table cannot disagree. The document also settles two data questions that were open on the ER
diagram: how a hotel price level is computed, and that images are provider URLs rather than a new
table."

**Slide 9 — the shell.**
"The second job was the React shell, and that one was urgent for a scheduling reason: in our plan it
is the predecessor of eight other activities — login, flights, hotels, packages, itinerary, booking,
admin and reviews pages. Three of my teammates were already waiting for it. It is in review now. All
routes of the application already exist; a page that is not implemented yet renders a placeholder
that names its WBS activity and its owner, so nobody has to invent a path or touch the router. There
is one API client that attaches the token, unwraps our response envelope and turns backend validation
errors into per-field messages, one auth context with protected and admin-only routes, and
forty-two shared components. Lint, type check, twenty unit tests and the production build run in
GitHub Actions and are green — the frontend CI step used to be a placeholder that only printed a
message."

**Slide 10 — hotel search on live data.**
"The third piece is my own module, the hotel search. It searches by city and dates, filters by
price, our rating, stars, amenities and board type, sorts five ways and pages, and the detail view
shows every room option with its board type and its free-cancellation deadline. Two things are worth
pointing out. First, it is verified against the real provider sandbox, not only against test data:
Istanbul, twentieth to twenty-second of December, two adults gives one hundred and eighty-seven
hotels with live prices, and adding a Wi-Fi and spa filter narrows it to one hundred and
thirty-four, each of which really has both. Second, the provider publishes its facilities as eight
hundred and twenty numbers, and we map one hundred and eighteen of them onto our own ten amenity
codes; anything we cannot map is ignored rather than guessed, so the filter never lies. If the
provider is rate limited or down, the search answers from seeded data and says so in the response,
which is the fallback requirement from our specification. Sixty-seven backend tests cover this,
including that failure path."

**Slide 11 — design report.**
"The third job is the Software Design Report, which is due on the seventh of December. The draft is
open as a pull request: architecture in four views, eleven architectural decisions each with the
alternative we rejected and why, class diagrams, the schema and API design, seven sequence diagrams
for the main flows, and a traceability table from every functional requirement to its module,
classes and wireframe. What I still need is one section per module from each owner, and I asked for
those by the second of December so that version 1.0 is ready two days before the deadline."

**If asked why your module was late.**
"In the plan the hotel API should have finished on the twenty-first of November, and it is in review
now instead. I took the shared work first on purpose: the wireframes and the React shell were
blocking five people, while my own module blocks nobody but me. Both are in review and the module
followed right after."

---

## 3. Demo script (exact commands)

Run everything **before** the presentation once, and keep the terminals open.

The hotel endpoints need the hotels branch until #23 is merged:
`git checkout feat/backend/d-03-hotel-search-api`. They answer on seeded data with no key at all; to
show live provider data, start the backend with `--app.hotels.provider=liteapi` and the key in the
environment (`APP_HOTELS_API_KEY`), never on the command line in front of the audience.

```bash
# Terminal 1 — infrastructure
cd travel-platform
cp .env.example .env            # first time only
docker compose up -d            # PostgreSQL 16 + Mailpit
docker compose ps               # both healthy

# Terminal 2 — backend
cd travel-platform/backend
./mvnw spring-boot:run          # or .\mvnw.cmd on Windows
# wait for: Started TravelPlatformApplication

# Terminal 3 — frontend (needs the app-shell branch until PR #17 is merged)
cd travel-platform
git checkout feat/frontend/d-12-app-shell
cd frontend
npm ci
npm run dev                     # http://localhost:5173
```

Demo steps, in this order:

1. **Swagger UI** — `http://localhost:8080/swagger-ui.html`. Show the Authentication, User
   Management and Health groups. Point out that the documentation is generated, not maintained.
2. **Register** — in Swagger, `POST /api/v1/auth/register` with a new email. Show the `201`, the
   token, and that the response contains no password field.
   *Then* send the same request again: the `400` with a clear message proves the duplicate rule.
3. **Validation** — `POST /api/v1/auth/register` with `"email": "not-an-email"` and a short
   password. Show the `data` object with one message per field. Say: "the frontend shows exactly
   these messages under the fields, it does not invent its own text".
4. **Protected endpoint** — `GET /api/v1/users/1` without the token → `401`. Click *Authorize*,
   paste the token, repeat → `200`.
5. **Frontend home** — `http://localhost:5173`. The green badge shows the live backend status; that
   call is the completion condition of the shell activity. Stop the backend and reload once to show
   the red "backend unreachable" badge, then start it again (optional, only if time allows).
6. **Register through the user interface** — show the form, the per-field errors, the toast, and the
   navigation changing after login (My Trips, My Bookings, user name, Log out).
7. **Protected route** — open `/bookings` in a private window: you are redirected to
   `/login?next=/bookings`. Log in and you land back on the page you asked for.
8. **Any module route** — `/hotels`, `/packages`, `/admin`. Each one renders the placeholder with
   its WBS id and owner. Say: "this is the frame the five other page activities now fill in".
9. **Hotel search** — in Swagger, `GET /api/v1/hotels/search` with `city=Istanbul`,
   `checkIn=2026-12-20`, `checkOut=2026-12-22`, `adults=2`, `currency=EUR`, `size=3`. Show the
   nightly and total price, the currency, the board type, the free-cancellation deadline, the price
   level and that `fallbackData` is `false`. Say: "our own rating is empty on purpose — the reviews
   module is not built yet, so we report no rating instead of a placeholder".
   Then add `amenities=WIFI&amenities=SPA` and show the smaller result set.
   Then `GET /api/v1/hotels/offers/{source}/{externalId}` with the same dates for the room options.
10. **GitHub** — the pull request list and a green pipeline run. One pull request per activity, review
   before merge, backend and frontend tested separately.

**If something fails during the demo:** the backend runs without Docker on an in-memory database:

```bash
cd backend
./mvnw spring-boot:run "-Dspring-boot.run.arguments=--spring.profiles.active=test --server.port=8080"
```

and the frontend tests can be shown instead of the live app: `cd frontend && npm test`.

---

## 4. Questions we should expect, and short answers

| Question | Answer |
| :-- | :-- |
| Why a monolith and not microservices? | Six part-time developers and one database. A layered monolith gives one build, one deployment and one transaction boundary; the module boundaries are packages and provider interfaces, so a split is possible later if it ever pays off. |
| How do you keep the database and the code in sync? | Flyway owns the schema and Hibernate runs with `ddl-auto: validate`, so if an entity and the frozen ER diagram disagree, the application refuses to start and the build fails. |
| What happens when a provider is down or rate limited? | Every provider is behind an interface. A 429 is retried with backoff; a failure returns a clear error plus seeded fallback data, flagged in the response so the interface can say so. Tests and CI always run on mock providers. |
| Offers expire — what does the user pay? | The price the user saw. A booking stores a price snapshot, and the payment uses that snapshot. If the provider offer has expired we ask the user to search again instead of silently re-pricing. |
| Is card data safe? | The gateway's hosted checkout page collects it; it never reaches our servers. A booking becomes confirmed only when the signed webhook arrives, and a replayed webhook does not change the result twice. |
| What is your test strategy? | Unit tests for services and rules, Spring MVC tests for controllers, repository tests against the database, Vitest plus Testing Library on the frontend. Module code is written test-first, and the failing test is a separate commit, so the history shows it. |
| How do you measure progress? | The work breakdown structure from the project plan: 38 activities with sizes and estimates. Today 7 are merged, 4 are in review, 3 are partial. Of the 21 activities planned to finish by today, 11 are done or in review. |
| The plan assumed a twenty percent gain from AI assistants — did it happen? | On documentation, boilerplate and tests, yes, clearly. On decisions, integration and provider behaviour, no — those took the full estimate. The effort risk in our plan covers exactly this, and it is why module work is behind while documents are ahead. |
| Why is the deployment not ready? | It is our top risk and it is scheduled for this week, before payment integration, because the payment webhook needs a publicly reachable URL. The set-up is provider-neutral Docker Compose, so any small virtual machine works. |
| Only four days for integration? | Yes, and we reduce the risk by integrating continuously: one response envelope, frozen status values, mock providers and a shared component library mean fewer surprises in that week. |
| Do the hotel filters work on live provider data or only on your test data? | On live data. The provider answers "which hotels are available for these dates"; price, rating, star, amenity and board filters, sorting, paging and the price level are all computed on our side, so they behave identically on live and on seeded data. Amenities needed one extra step: the provider publishes 820 facilities as numeric ids, and we map 118 of them onto our ten codes. |
| What happens to the hotel data you fetch? | A hotel row is written only when it is first really needed — a booking, a review or a package that uses it. A search never writes to the database, so we do not mirror a provider catalogue we do not own. |
| How is authorization enforced? | On the server: public endpoints are listed explicitly, everything else needs a valid token, and admin endpoints additionally need the admin role. The frontend guards mirror this for user experience only; they are not the security boundary. |

---

## 5. What each member should bring tomorrow

| Member | Bring |
| :-- | :-- |
| Murat | A running backend and Swagger on the demo machine; the GitHub pull-request list open in a tab; the answer on the cloud provider and when deployment lands |
| Berkay | One captured provider response open (the Duffel or LiteAPI sample) in case the limits question comes up |
| İnci | The deck, the frontend running on the shell branch, and the design report pull request open in a tab |
| Cumali | The status of the Requirement Analysis Report (it is not in the repository; if it exists elsewhere it should be committed before the presentation) |
| Anıl | The booking branch pull request open, ready to show the test-first commit sequence |
| Deniz | The ER diagram figures, and whether the three image URL columns are accepted for version 1.4 |

---

## 6. Numbers used in the deck (so we all quote the same ones)

| Figure | Value | Source |
| :-- | :-- | :-- |
| WBS activities | 38 | Project plan v1.1 |
| Complete / in review / partial / open | 7 / 5 / 3 / 23 | Repository state on 2026-11-29 |
| Activities planned to finish by today | 21, of which 12 are done or in review | Project plan schedule, section 5.1 |
| Commits on `main` | 38 | `git rev-list --count main` |
| Merged pull requests | 13, plus 4 opened this weekend | GitHub |
| Functional requirements | 62 | Requirements specification v1.1 |
| Use cases | 17 (UC-01 … UC-17) | Requirements specification v1.1 |
| Database tables | 20 | ER diagram v1.3 |
| Fixed status and enumeration values | 30 | Glossary v1.2 |
| Backend production classes / tests | 28 / 11 on `main`; 67 tests with the hotels branch; 15 test files on the booking branch | Repository |
| Live hotel search (Istanbul, 20–22 Dec, 2 adults) | 187 hotels; 134 with a Wi-Fi + spa filter | Verified against the provider sandbox on 2026-11-29 |
| Provider facilities mapped onto our amenity codes | 118 of 820 | `provider/liteapi-facility-amenities.json` |
| Frontend source files / components / tests | 71 / 42 / 20 | Repository |
| Specification and design documentation | about 3 400 lines across five documents | Repository |
