# Shahrud frontend

React 19 + TypeScript + Vite single-page app that consumes the Spring Boot REST API.
It includes traveler search, packages, trips, bookings and payment pages, plus admin pages,
shared routing, authentication and components.

## Run it

```bash
cd frontend
npm ci                 # first time: npm install
cp .env.example .env   # optional, the default points at http://localhost:8080/api/v1
npm run dev            # http://localhost:5173
```

The backend must be running (see the repository README: `docker compose up -d` and
`mvn spring-boot:run` in `backend/`). `/` shows the landing page to guests and the traveler home
to signed-in users.

| Script | What it does |
| --- | --- |
| `npm run dev` | Vite dev server with hot reload |
| `npm run build` | Type check and production build into `dist/` |
| `npm run preview` | Serve the production build locally |
| `npm run lint` | ESLint over the whole project |
| `npm test` | Vitest unit tests (jsdom + Testing Library) |
| `npm run test:watch` | Vitest in watch mode |

CI runs lint, type check, tests and build on every pull request that touches `frontend/`
(`.github/workflows/frontend-ci.yml`).

## Layout

```
src/
├── api/            HTTP client, shared types, one module per endpoint group
│   ├── client.ts   base URL, JWT header, ApiResponse unwrapping, ApiError
│   ├── types.ts    shared DTO types, status values and amenity codes
│   ├── auth.ts     authentication and current-user requests
│   └── health.ts   /health
├── auth/           AuthProvider, useAuth, ProtectedRoute, RoleRoute
├── components/     shared component library (see docs/ui/ui-design_v1.2.md section 3)
│   ├── layout/     AppLayout, AdminLayout, AuthShell, SearchLayout, Navbar, Footer, PageHeader, ...
│   ├── form/       Button, FormField, Input, Select, DateInput, CheckboxGroup, SearchBar, ...
│   ├── data/       Card, ResultList, Table, SegmentedTabs, StatCard, SummaryRail, Modal, ...
│   └── map/        shared map components
├── hooks/useAsync  loading / error / data state for one API call
├── pages/          feature pages; module-pages.tsx re-exports several page modules
├── router.tsx      the route map of the whole application
└── styles/         tokens.css (design tokens) and global.css (component classes)
```

## How to add your module's page

1. Check `src/router.tsx` and the existing feature pages before adding or changing a route.
   The screens in `docs/ui/flow/` are historical references; current routes and pages may differ.
   Do not present invented data as a real API result.
2. Put your API calls in `src/api/<module>.ts` and use the `api` helper, never `fetch` directly:

   ```ts
   import { api } from './client'
   export function searchHotels(query: HotelSearchQuery) {
     return api.get<HotelSearchResult>('/hotels/search', { query })
   }
   ```

   The helper adds the JWT, unwraps the `ApiResponse<T>` envelope and throws `ApiError`
   (with `fieldErrors` for 400 validation responses).
3. Build the page from the shared components (`import { Card, ResultList } from '../components'`)
   and handle the four states with `useAsync` + `ResultList`:

   ```tsx
   const { data, loading, error, reload } = useAsync(() => searchHotels(query), [query])
   ```
4. Reuse tokens in `src/styles/tokens.css` and existing feature styles and components where
   appropriate. See `docs/ui/ui-design_v1.2.md` for the current design notes.

   Four shared components exist because the flow asks for the same thing on several screens:
   `SegmentedTabs` (the chip row with counts, screens 15 and 23), `StatCard` (the admin figures,
   screen 18), `SummaryRail` (the booking box, screens 08, 10 and 11) and `AuthShell` (screen 01).
   Navigation is defined by the shared layout components rather than individual pages.
5. Write at least one Vitest test next to your page (`*.test.tsx`) and keep `npm run lint`,
   `npx tsc --noEmit` and `npm test` green before opening the pull request.

## Conventions

- Status values, item types and amenity codes are defined in `src/api/types.ts`; see also
  `docs/glossary_v1.5.md`.
- Status chips always go through `StatusBadge`, so colours stay consistent.
- Prices always go through `PriceTag` with the provider's currency; the app never converts
  currencies.
- Our own average rating and an external provider rating are always labelled separately
  (`RatingSummary` with `source="ours" | "provider"`).
- No `window.alert` / `window.confirm`: use `Modal`, `ConfirmDialog` and `useToast()`.
- Protected pages go inside `<ProtectedRoute />`, admin pages inside `<RoleRoute role="ADMIN" />`.

## Authentication and contract notes

- The stored JWT is used to load the current user from `GET /auth/me` when the app starts.
- New bookings return their server-resolved price and payment deadline. A newly retrieved provider
  price can differ from an earlier display; the default deadline is up to one hour and may be
  shorter for a flight.
- The root `openapi.yaml` exists but needs reconciliation with the controllers; consult generated
  Swagger for current endpoints.
- Logout is client-side only (the token is dropped); there is no token revocation endpoint.
