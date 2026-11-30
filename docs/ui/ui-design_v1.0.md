# UI Design — Wireframes, Theme and Component List

**Project:** Travel and Tourism Planning & Booking Platform (Group Bohemian Software, BLG 411E)
**Activity:** WBS-13.5 — UI design: wireframes, theme and component list
**Owner:** İnci Ganbarlı (UI/UX Lead)
**Version:** 1.0
**Date:** 28 Nov 2026
**Based on:** Project Plan v1.1, Requirements Specification v1.1, Glossary v1.2, ER diagram v1.3, Travel API Research v1.0

> **Source of truth for the look.** The team design flow (`docs/ui/flow/`, 24 screens exported
> from the flow document) fixes the colours, the wording and the order of the information. The
> wireframes and the component list in this document fix the layout and the inventory. Where the
> two disagree, the screens win, and this document is corrected.

**Completion condition (from the plan):** wireframes for all main pages and a theme approved by the team.
This document is the input for **WBS-13.6** (React app shell and shared components) and for the UI
section of the **Software Design Report** (WBS-14.4).

---

## 1. Design principles

1. **One pattern per job.** Flights, hotels and packages are all "search → filter → compare → detail",
   so they share one result-list pattern. Admin screens are all "filter bar → table → confirm modal".
   A new page should be assembled from existing components, not from new CSS.
2. **The glossary is the UI vocabulary.** Status chips, item types, amenity names and role names use the
   glossary values (v1.2 §4) exactly. No screen invents a label such as "Paid" or "Waiting".
3. **Honest data.** Prices are shown in the currency the provider returned (Duffel returns EUR, LiteAPI
   returns the requested currency); the platform never converts silently. Offers are short-lived, so an
   expired offer shows "search again" instead of a stale price (travel-api-research v1.0 §7).
4. **Two ratings are two things.** `rating` from the provider and the average of our own `reviews` are
   always labelled separately (research doc §4).
5. **Guests can browse, members can act.** Search, detail and package pages are public; booking, trips,
   profile and admin need a token (requirements v1.1 UT-01).
6. **Accessible by default.** Keyboard reachable, visible focus ring, text contrast ≥ 4.5:1, every input
   has a `<label>`, errors are text (never colour only), and no `window.confirm` / `alert`.

## 2. Theme

### 2.1 Colour tokens

Defined once as CSS custom properties in `frontend/src/styles/tokens.css` (shipped by WBS-13.6).
Components never hard-code a hex value.

| Token | Value | Purpose |
| --- | --- | --- |
| `--color-bg` | `#fff7ec` | Page background, warm cream |
| `--color-surface` | `#ffffff` | Cards, tables, inputs |
| `--color-surface-alt` | `#fdf2e2` | Table heads and rails (tint of the page) |
| `--color-border` | `#e6d9d0` | Hairlines |
| `--color-border-strong` | `#cdb9d0` | Input borders |
| `--color-text` | `#2a0f2e` | Body and headings, plum (15.1:1 on the page) |
| `--color-text-strong` | `#17081b` | Display headings |
| `--color-text-muted` | `#5c4a60` | Secondary text (7.4:1 on the page) |
| `--color-primary` | `#2a0f2e` | Navbar, primary buttons |
| `--color-primary-hover` | `#3a2340` | Hover |
| `--color-primary-weak` | `#e4d3e6` | Selected rows, chips |
| `--color-accent` | `#ffdd23` | Search band and emphasis; text on it is always plum |
| `--color-highlight` | `#fdf0ae` | Highlighted table cells and chosen rows |
| `--color-coral` | `#ff7a74` | The one action a screen is about |
| `--color-coral-strong` | `#c8352f` | Hover and destructive |
| `--color-purple` | `#6e1a72` | Links and focus ring |

All values except `--color-surface-alt` and `--color-highlight` are taken from the design flow
itself; those two are tints of a colour that is. White text is never placed on coral or on yellow:
both carry plum text, which keeps the contrast above 4.5:1.

Dark mode is **not** in scope for v1.0 (not a requirement). The tokens are defined so that a
`@media (prefers-color-scheme: dark)` block can be added later without touching components.

### 2.2 Status colour map (glossary v1.2 §4)

One `<StatusBadge value="..." />` component owns this map; no page re-implements it.

| Domain | Value | Token |
| --- | --- | --- |
| Booking | `PENDING_PAYMENT` | warning |
| Booking | `CONFIRMED` | success |
| Booking | `COMPLETED` | info |
| Booking | `CANCELLED` | danger |
| Booking | `EXPIRED` | muted |
| Payment | `PENDING` | warning |
| Payment | `SUCCEEDED` | success |
| Payment | `FAILED` | danger |
| Payment | `REFUND_PENDING` | warning |
| Payment | `REFUNDED` | success |
| Payment | `REFUND_FAILED` | danger |
| Review | `PUBLISHED` | success |
| Review | `DELETED` | muted |

Every badge shows the human label **and** the status text, so colour is never the only signal.

### 2.3 Typography

System font stack (no web font download, keeps the Vite build and the demo fast):
`-apple-system, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif`.

| Token | Size / line-height | Use |
| --- | --- | --- |
| `--font-size-xs` | 12 / 16 | Captions, table meta |
| `--font-size-sm` | 14 / 20 | Secondary text, labels |
| `--font-size-base` | 16 / 24 | Body, inputs |
| `--font-size-lg` | 18 / 26 | Card titles |
| `--font-size-xl` | 24 / 32 | Page titles (`h1`) |
| `--font-size-2xl` | 30 / 38 | Hero only |

Weights: 400 body, 600 labels and buttons, 700 page titles. One `h1` per page, headings never skip a level.

### 2.4 Spacing, radius, shadow, breakpoints

- Spacing scale (4px base): `--space-1` 4, `-2` 8, `-3` 12, `-4` 16, `-5` 24, `-6` 32, `-7` 48, `-8` 64.
- Radius: `--radius-sm` 4, `--radius-md` 8, `--radius-lg` 12, `--radius-pill` 999.
- Shadow: `--shadow-sm` cards, `--shadow-md` dropdowns and modals. No shadow on flat surfaces.
- Container: max-width 1200px, 16px side gutter, centred.
- Breakpoints: `sm` 640, `md` 768, `lg` 1024, `xl` 1280. Mobile first.
- Minimum touch target 40×40px.

## 3. Component list

Shipped by WBS-13.6 in `frontend/src/components/`. "Owner" is the member who first needs it;
changes to a shared component go through a pull request that the UI/UX Lead reviews.

### 3.1 Layout

| Component | Props (summary) | Used by |
| --- | --- | --- |
| `AppLayout` | — | every traveller route: skip link, navbar, `main`, footer |
| `Navbar` | — (reads auth context) | all |
| `Footer` | — | all |
| `Container` | `size`, `children` | all |
| `PageHeader` | `title`, `subtitle`, `actions` | all |
| `AdminLayout` | — (reads auth context) | WBS-8.2; **replaces** the traveller frame, see below |
| `AuthShell` | `title`, `subtitle`, `formTitle`, `other`, `children` | sign in and register (screen 01) |
| `SearchLayout` | `filters`, `children` | the three search pages |
| `SkipLink` | `targetId` | inside both layouts |
| `ModulePlaceholder` | `wbs`, `owner`, `title`, `description`, `screen`, `nextSteps` | every route not implemented yet |
| `Grid` | `columns`, `gap` | card grids |

`AdminLayout` is not a variant of `AppLayout`. The design flow gives the admin its own screen
(screens 18 to 25): a dark rail on the left carries the six sections, the signed-in admin and sign
out, and the content fills the rest. So the admin branch of the route map sits **beside**
`AppLayout`, not inside it, and `AdminLayout` brings its own skip link and `main`. The six sections
are Overview, Bookings, Users, Packages, Offerings and Reviews; "Offerings" is what the flow calls
the catalogue the agency keeps itself.

### 3.2 Form

| Component | Props (summary) | Used by |
| --- | --- | --- |
| `Button` | `variant` (primary/secondary/ghost/danger/on-primary/accent), `size`, `loading`, `disabled`, `block` | all |
| `FormField` | `label`, `htmlFor`, `error`, `hint`, `required` | all forms |
| `Input` | native props + `invalid` | all forms |
| `Textarea` | native props | review form |
| `Select` | `options`, native props | filters, sorting |
| `DateInput` | native `type="date"` wrapper, `min`, `max` | search forms, trips |
| `Checkbox`, `CheckboxGroup` | `options`, `value`, `onChange` | amenity / stars filters |
| `RadioGroup` | `options`, `value`, `onChange` | board type, sort |
| `NumberStepper` | `min`, `max`, `value` | guests, rooms, travellers |
| `RatingInput` | `value` 1–5, `onChange` | review form (WBS-12.2) |
| `SearchBar` | `tabs`, `activeTab`, `onSubmit`, `submitLabel`, `tone` (`panel` / `band`) | home, search pages |

`tone` picks between the two shapes the flow uses: `panel` is the bordered box that sits on a page
(screen 05), `band` is the yellow strip under the title on the home page (screen 02), where the
three search types are underlined text rather than buttons. `accent` on `Button` is the coral
action a screen is about, and it carries plum text, never white.

### 3.3 Data display

| Component | Props (summary) | Used by |
| --- | --- | --- |
| `Card` | `header`, `media`, `footer`, `children` | hotels, packages, offers |
| `ResultList` | `items`, `renderItem`, `loading`, `error`, `empty` | all three search pages |
| `FilterPanel` | `children`, `onClear` | flight / hotel / package search |
| `SortSelect` | `options`, `value` | search pages |
| `CompareTable` | `items`, `fields` | FR-09 flights, FR-12 hotels |
| `PriceTag` | `amount`, `currency`, `unit` | everywhere a price appears |
| `Stars` | `value`, `max`, `label` | hotel stars, ratings |
| `RatingSummary` | `average`, `count`, `source` (`ours` / `provider`) | hotel + package detail |
| `StatusBadge` | `domain`, `value` | bookings, payments, reviews |
| `Badge` | `tone`, `children` | amenities, board type, "direct" |
| `Table` | `columns`, `rows`, `empty` | admin screens |
| `Pagination` | `page`, `pageCount`, `onChange` | all lists |
| `Tabs` | `items`, `active` | hotel / package detail |
| `Steps` | `steps`, `current` | checkout |
| `SegmentedTabs` | `options` (`label`, `count`), `value`, `onChange`, `label` | my bookings (15), review queue (23) |
| `StatCard` | `label`, `value`, `note`, `tone` | admin overview (18) |
| `SummaryRail` | `title`, `totalLabel`, `totalValue`, `note`, `action`, `children` | checkout (11), hotel detail (08), package detail (10) |
| `Modal` | `open`, `title`, `onClose`, `footer` | confirmations |
| `ConfirmDialog` | `message`, `confirmLabel`, `tone` | delete / cancel actions |
| `Toast` + `useToast()` | `tone`, `message` | all mutations |
| `Spinner`, `Skeleton` | `lines`, `height` | loading states |
| `EmptyState` | `title`, `description`, `action` | empty lists |
| `ErrorMessage` | `message`, `onRetry` | failed requests |

`SegmentedTabs` is a group of buttons with `aria-pressed`, not a tab list, because it filters a list
that is already on the page. `StatCard` states its trend as text ("+8% on previous 14 days") and
never as a colour alone.

### 3.4 Routing and auth

| Component / hook | Purpose |
| --- | --- |
| `AuthProvider` + `useAuth()` | token in memory + `localStorage`, current user, `login/register/logout` |
| `ProtectedRoute` | redirects guests to `/login?next=<path>` |
| `RoleRoute role="ADMIN"` | 403 page for non-admins |
| `apiClient` | base URL from `VITE_API_BASE_URL`, `Bearer` header, unwraps `ApiResponse<T>`, maps validation maps to field errors, single redirect on 401 |

## 4. Page inventory and wireframes

Figures are in `docs/ui/figures/` (SVG, low fidelity: layout and content only, not final visuals).

| Figure | Screen(s) | WBS | FR / UC |
| --- | --- | --- | --- |
| [Fig 1](figures/ui-fig01-app-shell.svg) | App shell, layout slots | 13.6 | — |
| [Fig 2](figures/ui-fig02-home.svg) | Home / landing, search entry | 13.6 | FR-07, FR-10, FR-14 |
| [Fig 3](figures/ui-fig03-auth.svg) | Login, register, password reset | 1.2 | FR-01–FR-04 / UC-01–UC-03 |
| [Fig 4](figures/ui-fig04-flight-search.svg) | Flight search, filter, compare, detail | 2.4 | FR-07–FR-09 / UC-05 |
| [Fig 5](figures/ui-fig05-hotel-search.svg) | Hotel search, filter, compare | 3.2 | FR-10–FR-12 / UC-06 |
| [Fig 6](figures/ui-fig06-hotel-detail.svg) | Hotel detail, room options | 3.2 | FR-12 / UC-06 |

> **Which UI document wins.** Three sets of screens exist, and they do not compete:
>
> 1. **The design flow** (`docs/ui/flow/`) is the look: colours, wording, the order of the
>    information. The hotel screens are built to it.
> 2. **This document** is the layout and the component inventory: which component exists, what it
>    is called, which page uses it, and the rules that hold across pages (status colours, currency,
>    the two ratings, accessibility).
> 3. **The UI sketches in the Requirements Analysis Report** are illustrative, as its author put
>    it: they exist so that the requirements can be pictured. They are a useful check that a page
>    carries the right information, not a specification of how it looks.
>
> So a disagreement about appearance is settled by the flow, a disagreement about which component
> to use is settled here, and a disagreement about what a page must contain is settled by the
> requirements. The team can of course change the flow; this note records the order, not a veto.

### 4.0 The design flow

`docs/ui/flow/` holds the 24 screens of the team design flow with an index that maps each screen to
its WBS activity and owner, the three paths the flow describes (find and choose, pay and manage,
agency admin), and the list of fields the screens need that the API does not return yet. The hotel
screens (`04-hotel-results`, `08-hotel-detail`, `09-compare-hotels`) are implemented in the hotel
pages; the other screens are the brief for the member who owns them.

### 4.1 Route map (owned by WBS-13.6)

```
/                         home                      public
/flights                  flight search             public
/flights/:offerId         flight detail             public
/hotels                   hotel search              public
/hotels/:source/:externalId  hotel detail           public
/packages                 package list              public
/packages/:id             package detail            public
/login /register          auth                      public
/forgot-password /reset-password                     public
/trips  /trips/:id  /trips/:id/print                 protected
/checkout/:bookingId      checkout + payment return  protected
/bookings  /bookings/:id  my bookings                protected
/profile                  profile + preferences      protected
/admin  /admin/users  /admin/bookings
/admin/packages  /admin/activities  /admin/reviews   ADMIN only
*                         404                        public
```

A provider hotel is addressed by its source and the provider's own identifier rather than by a
numeric id, because a hotel row exists in our database only after its first local use
(ER v1.3, decision 2). The stay travels in the query string, so the detail page prices the same
nights the result list showed.

The `/admin` branch is the one route group that does **not** render inside `AppLayout`: it renders
inside `AdminLayout`, which brings its own frame (3.1).

### 4.2 Navigation (fixed by the design flow)

The bar carries four items in this order, and a round chip with the signed-in traveller's initials:

| Item | Route | Shown to | Also marked current on |
| --- | --- | --- | --- |
| Search | `/` | everyone | `/flights*`, `/hotels*` |
| Packages | `/packages` | everyone | `/packages/:id` |
| My trips | `/trips` | signed in | `/trips/*` |
| Bookings | `/bookings` | signed in | `/bookings/*`, `/checkout/*` |
| Admin | `/admin` | ADMIN only | `/admin/*` |

Flights and hotels are deliberately **not** separate items: in the flow they are tabs inside the
search on the home page, so a flight or hotel route keeps **Search** marked. A guest sees the two
public items plus "Log in" and "Create account".

## 5. Responsive rules

| Screen | Mobile (< 768) | Desktop (≥ 1024) |
| --- | --- | --- |
| Search pages | filters in a full-screen drawer behind a "Filters" button; results one per row | filter rail 256px left, results right |
| Detail pages | gallery, then summary, then tabs, stacked | gallery left, summary card right, tabs below |
| Itinerary | one day per screen with a day switcher | days as columns side by side |
| Admin tables | cards with label–value pairs | full table |
| Navbar | hamburger menu | full horizontal nav |
| Admin rail | rail above the content, sections wrap in a row | 220px rail left, sections in a column |
| Home search band | fields stack, band keeps the full width of the window | fields in one row with the action |

## 6. Decisions this document settles

These two ER-diagram open items (ER v1.3 "Open items", both assigned to İnci) are decided here:

1. **`hotels.price_level`** uses the same rule as packages (ER decision 20): a hotel's nightly price is
   compared with the other hotels in the same search result set, and the level is
   `1 + floor(5 × c / n)` where `c` is the number of hotels with a lower nightly price and `n` the number
   of hotels in the set. Reason: the user sees one meaning of "$$$" across hotels and packages. The value
   is stored on the hotel record when the hotel is persisted and refreshed on later searches.
2. **Images.** No image table. `hotels` gets `main_photo_url` and `thumbnail_url` (`varchar(500)`, both
   nullable) filled from the LiteAPI `main_photo` / `thumbnail` fields; packages keep a single
   `cover_image_url`. Every image has `alt` text and a placeholder for a missing or broken URL.
   Reason: images come from the provider as URLs, so storing more than the URL adds no value for the demo.

## 7. Open questions for the team

| # | Question | Needed from | Needed by |
| --- | --- | --- | --- |
| 1 | `openapi.yaml` (WBS-13.4) is not in the repo; the frontend types are generated from the contract | Murat | before WBS-3.2 |
| 2 | `HotelProvider` / `FlightProvider` interface and the normalized offer model (WBS-2.2, still open in travel-api-research §6) | Berkay + İnci | before WBS-3.1 |
| 3 | Price display when flights are EUR and hotels are another currency: show each in its own currency (proposed) | team | WBS-14.4 |
| 4 | Confirm `main_photo_url` / `thumbnail_url` / `cover_image_url` columns in the next ER revision | Deniz | with the hotels migration |
| 5 | The home page needs a next-trip summary, a recommendation rail and a "leaving soon" package list; none of the three endpoints exists. The panels are in place and name their owner rather than showing invented rows | Cumali (trips, packages), Deniz (recommendations) | before integration week |

## 8. Review and approval

| Member | Role in this review | Status |
| --- | --- | --- |
| Murat Toprak | auth pages, protected routes, API contract | pending |
| Mehmet Berkay Balcı | flight pages, review slot | pending |
| Cumali Sarı | package and itinerary pages, glossary wording | pending |
| Anıl Tevek | checkout and booking pages | pending |
| Deniz Sipahi | admin pages, ER column additions (§6) | pending |

Approval rule: one pull-request review each; a comment on a figure is enough to request a change.
Changes after approval bump the minor version of this document and are listed in a changelog section.
