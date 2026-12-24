# UI Design — Wireframes, Theme and Component List

**Project:** Shahrud (Group Bohemian Software, BLG 411E)
**Activity:** WBS-13.5 — UI design: wireframes, theme and component list
**Owner:** İnci Ganbarlı (UI/UX Lead)
**Version:** 1.2
**Date:** 24 Dec 2026
**Based on:** Project Plan v1.4, Requirements Specification v1.4, Glossary v1.5, ER diagram v1.5, Travel API Research v1.1 and code at `6d14962`

The original flow images and wireframes are historical design references, not verified screenshots of the current application. This revision records subsequent package, booking and administration changes.

> **Design reference.** The team design flow (`docs/ui/flow/`, 24 exported screens) records the
> earlier visual design. The current implementation is the reference for shipped behaviour and
> layout; the screens are not a specification of later package and booking changes.

**Completion condition (from the plan):** wireframes for all main pages and a theme approved by the team.
The 24 screens in `docs/ui/flow/` are that wireframe set; section 4 points to them.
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

The app bundles Archivo Variable and uses system fonts as fallbacks:
`"Archivo Variable", "Segoe UI", -apple-system, Roboto, "Helvetica Neue", Arial, sans-serif`.
Headings and prices use a narrower width setting.

| Token | Size / line-height | Use |
| --- | --- | --- |
| `--font-size-xs` | 12 / 16 | Captions, table meta |
| `--font-size-sm` | 14 / 20 | Secondary text, labels |
| `--font-size-base` | 16 / 24 | Body, inputs |
| `--font-size-lg` | 18 / 26 | Card titles |
| `--font-size-xl` | 24 / 32 | Page titles (`h1`) |
| `--font-size-2xl` | 32px | Larger headings |
| `--font-size-display` | 44px | Display headings |

Weights: 400 body, 600 labels and buttons, 700 page titles. One `h1` per page, headings never skip a level.

### 2.4 Spacing, radius, shadow, breakpoints

- Spacing scale (4px base): `--space-1` 4, `-2` 8, `-3` 12, `-4` 16, `-5` 24, `-6` 32, `-7` 48, `-8` 64.
- Radius: `--radius-sm` 3, `--radius-md` 6, `--radius-lg` 10, `--radius-pill` 999; larger card radii are also available.
- Shadow: `--shadow-sm` cards, `--shadow-md` dropdowns and modals. No shadow on flat surfaces.
- Container: max-width 1120px, 16px side gutter, centred.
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
| `ModulePlaceholder` | `wbs`, `owner`, `title`, `description`, `screen`, `nextSteps` | placeholder for an unfinished route when needed |
| `Grid` | `columns`, `gap` | card grids |

`AdminLayout` is not a variant of `AppLayout`. The design flow gives the admin its own screen
(screens 18 to 25): a dark rail on the left carries the six sections, the signed-in admin and sign
out, and the content fills the rest. So the admin branch of the route map sits **beside**
`AppLayout`, not inside it, and `AdminLayout` brings its own skip link and `main`. The six sections
are Overview, Bookings, Users, Packages, Reviews and Slides.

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

## 4. Page inventory and the design flow

The screens themselves are the 24 images in `docs/ui/flow/` (section 4.0). This section keeps the
inventory that the screens do not carry: the route map, the navigation order and the page owners.

> The original design flow and Requirements Analysis sketches are historical references. For
> implemented routes and appearance, check the current frontend; review any new design changes
> against the requirements and with the team.

### 4.0 The design flow

`docs/ui/flow/` holds the historical team design flow and its index. Current package details let a traveler select a dated starting flight and show “Starting from” before selection and the total afterward. Admin package editing includes starting and optional return flights, capacity, occupancy prices and private component-cost estimates. My Bookings supports permitted actions and ordering; the home calendar links to booking details.

The home calendar offers “Back to today”. Hotel details present returned amenities as chips. The
admin package form groups its fields into responsive rows. Pay-later messaging states up to one
hour; the flight confirmation dialog displays the actual booking deadline when available. A booking
may contain a newly retrieved provider price if the matching shown offer is no longer in server memory.

### 4.1 Route map (owned by WBS-13.6)

```
/                         home                      public
/search                   search                    public
/flights                  flight search             public
/flights/compare          flight comparison         public
/flights/:offerId         flight detail             public
/hotels                   hotel search              public
/hotels/compare           hotel comparison          public
/hotels/:source/:externalId  hotel detail           public
/packages                 package list              public
/packages/:id             package detail            public
/login /register          auth                      public
/forgot-password /reset-password                     public
/mock-payment/:token      mock gateway              public
/plan /my-packages /my-packages/:packageId           protected
/summary /payment-result                             protected
/trips  /trips/:id  /trips/:id/print                 protected
/checkout/:bookingId      checkout + payment return  protected
/bookings  /bookings/:id  my bookings                protected
/profile                  profile + preferences      protected
/admin  /admin/users  /admin/bookings
/admin/packages  /admin/reviews  /admin/slides        ADMIN only
*                         404                        public
```

A provider hotel is addressed by its source and provider identifier rather than its local numeric
ID. The stay travels in the query string, so the detail page prices the same nights as the results.

The `/admin` branch is the one route group that does **not** render inside `AppLayout`: it renders
inside `AdminLayout`, which brings its own frame (3.1).

### 4.2 Navigation

The bar carries four items in this order, and a round chip with the signed-in traveller's initials:

| Item | Route | Shown to | Also marked current on |
| --- | --- | --- | --- |
| Search | `/search` | everyone | `/flights*`, `/hotels*` |
| Packages | `/packages` | everyone | `/packages/:id` |
| My packages | `/my-packages` | signed in | `/plan*` |
| My bookings | `/bookings` | signed in | `/bookings/*`, `/checkout/*`, `/summary*` |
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
2. **Images.** Provider image URLs are kept as URLs. New uploaded pictures are stored in the `uploaded_pictures` database table and served under `/uploads/`; package and other content can reference their URLs.

## 7. Open questions for the team

| # | Question | Needed from | Needed by |
| --- | --- | --- | --- |
| 1 | Reconcile the existing static `openapi.yaml` with current controllers and generated Swagger. | team | before release |
| 2 | Verify provider results and the deployed booking, payment and upload flows end to end. | team | before release |
| 3 | Review current screens against the historical wireframes and replace outdated images when approved. | team | before release |

## 8. Review and approval

| Member | Role in this review | Status |
| --- | --- | --- |
| Murat Toprak | auth pages, protected routes, API contract | pending |
| Mehmet Berkay Balcı | flight pages, review slot | pending |
| Cumali Sarı | package and itinerary pages, glossary wording | pending |
| Anıl Tevek | checkout and booking pages | pending |
| Deniz Sipahi | admin pages, ER column additions (§6) | pending |

Approval rule: one pull-request review each; a comment on a section or on the matching flow screen
is enough to request a change. Changes after approval bump the minor version of this document and
are listed in a changelog section.
