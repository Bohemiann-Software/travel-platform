# Demo cheat sheet — 30 November, 08:00

One page. Print it or keep it open; the full script is in `speaker-notes-2026-11-30.md`.

## Start 20 minutes before (three terminals)

```bash
# 1 — infrastructure
cd travel-platform && docker compose up -d && docker compose ps

# 2 — backend (hotel endpoints need this branch until #23 is merged)
cd travel-platform && git checkout feat/backend/d-03-hotel-search-api
cd backend && ./mvnw spring-boot:run          # .\mvnw.cmd on Windows
# wait for: Started TravelPlatformApplication

# 3 — frontend (needs #17's branch until it is merged)
cd travel-platform && git checkout feat/frontend/d-12-app-shell
cd frontend && npm ci && npm run dev          # http://localhost:5173
```

**If Docker refuses to start** — the backend runs on an in-memory database instead, everything in
the demo still works except the mail sink:

```bash
cd backend
./mvnw spring-boot:run "-Dspring-boot.run.arguments=--spring.profiles.active=test --server.port=8080"
```

**If the frontend will not start** — show `npm test` (20 passing tests) and the wireframes in
`docs/ui/figures/` instead. The deck needs no running system at all.

## Tabs to open before you start

1. `http://localhost:8080/swagger-ui.html`
2. `http://localhost:5173`
3. GitHub pull request list
4. The deck (`sprint-review-2026-11-30.html`)

## The run, in order

| # | Where | What |
| :-- | :-- | :-- |
| 1 | Swagger | Endpoint groups: Authentication, Users, Hotels, Health |
| 2 | Swagger | `POST /auth/register` with a new email → 201, token, no password in the response |
| 3 | Swagger | Same request again → 400 "email already in use" |
| 4 | Swagger | Register with `"email": "abc"` and a 3-character password → 400 with one message per field |
| 5 | Swagger | `GET /users/1` without token → 401 · Authorize with the token · repeat → 200 |
| 6 | Swagger | `GET /hotels/search?city=Istanbul&checkIn=2026-12-20&checkOut=2026-12-22&adults=2&currency=EUR&size=3` |
| 7 | Swagger | Same call plus `amenities=WIFI&amenities=SPA` → fewer hotels, all with both codes |
| 8 | Swagger | `GET /hotels/offers/MOCK/{externalId}?checkIn=2026-12-20&checkOut=2026-12-22` → room options |
| 9 | Browser | Home page: green badge = live backend status |
| 10 | Browser | Register through the form → field errors, toast, navigation changes after login |
| 11 | Browser | Open `/bookings` in a private window → redirected to `/login?next=/bookings` |
| 12 | Browser | `/hotels`, `/packages`, `/admin` → placeholder names its WBS activity and owner |
| 13 | GitHub | Pull request list, one per activity, green pipelines |

Say on step 6: "our own rating is empty on purpose — the reviews module is not built yet, so we
report no rating instead of a placeholder number".

## Numbers to remember

| | |
| :-- | :-- |
| WBS activities | 38 → 7 complete, 5 in review, 3 partial, 23 open |
| Planned to finish by today | 21, of which 12 are done or in review |
| Repository | 38 commits on `main`, 13 merged pull requests, 4 opened this weekend |
| Specification | 62 functional requirements, 17 use cases, 20 tables, 30 fixed status values |
| Tests | 67 backend, 20 frontend, all green in CI |
| Live hotel search | 187 hotels in Istanbul; 134 with a Wi-Fi + spa filter |
| Amenities | 118 of the provider's 820 facilities mapped onto our 10 codes |

## Your slides: 8, 9, 10, 11

8 UI design (wireframes, theme, one status colour everywhere) · 9 React shell (unblocked eight
activities, 42 components, CI green) · 10 Hotel search on live provider data · 11 Design report
(due 7 December, module sections needed by 2 December).

If asked why your module was late: the shared work came first on purpose — the wireframes and the
shell were blocking five people, the module was blocking only me; both are in review now.
