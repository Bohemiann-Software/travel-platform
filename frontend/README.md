# Frontend — React app shell (WBS-13.6)

React 19 + TypeScript + Vite single-page app that consumes the Spring Boot REST API.
This is the shared shell every module builds its pages in: routing, the API client, the auth
context and the component library are already here, so a module activity only adds its own pages
and its own API calls.

## Run it

```bash
cd frontend
npm ci                 # first time: npm install
cp .env.example .env   # optional, the default points at http://localhost:8080/api/v1
npm run dev            # http://localhost:5173
```

The backend must be running (see the repository README: `docker compose up -d` and
`mvn spring-boot:run` in `backend/`). The home page shows the result of `GET /api/v1/health`, so
you can see immediately whether the API is reachable.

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
│   ├── types.ts    DTO types + glossary status values and amenity codes
│   ├── auth.ts     /auth/login, /auth/register, /users/{id}
│   └── health.ts   /health
├── auth/           AuthProvider, useAuth, ProtectedRoute, RoleRoute
├── components/     shared component library (see docs/ui/ui-design_v1.0.md section 3)
│   ├── layout/     AppLayout, AdminLayout, SearchLayout, Container, Navbar, Footer, PageHeader, Grid
│   ├── form/       Button, FormField, Input, Select, DateInput, CheckboxGroup, RadioGroup, ...
│   └── data/       Card, ResultList, Table, StatusBadge, PriceTag, Modal, Toast, EmptyState, ...
├── hooks/useAsync  loading / error / data state for one API call
├── pages/          one file per page; module-pages.tsx holds the placeholders
├── router.tsx      the route map of the whole application
└── styles/         tokens.css (design tokens) and global.css (component classes)
```

## How to add your module's page

1. Your route already exists in `src/router.tsx` and renders a placeholder from
   `src/pages/module-pages.tsx` that names your WBS activity. Replace that placeholder with your
   page (move it into its own file, for example `src/pages/HotelSearchPage.tsx`).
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
4. Use the tokens in `src/styles/tokens.css` for any new styling. No hard-coded colours, and no new
   CSS file unless the component list in the UI design document is missing something — in that case
   add the component to `src/components` so everybody gets it.
5. Write at least one Vitest test next to your page (`*.test.tsx`) and keep `npm run lint`,
   `npx tsc --noEmit` and `npm test` green before opening the pull request.

## Conventions

- Status values, item types and amenity codes come from `src/api/types.ts`, which mirrors
  `docs/glossary_v1.2.md` section 4. Never write a status string by hand.
- Status chips always go through `StatusBadge`, so colours stay consistent.
- Prices always go through `PriceTag` with the provider's currency; the app never converts
  currencies.
- Our own average rating and an external provider rating are always labelled separately
  (`RatingSummary` with `source="ours" | "provider"`).
- No `window.alert` / `window.confirm`: use `Modal`, `ConfirmDialog` and `useToast()`.
- Protected pages go inside `<ProtectedRoute />`, admin pages inside `<RoleRoute role="ADMIN" />`.

## Known gaps (tracked with the team)

- `GET /auth/me` does not exist yet, so the logged-in user is cached in `localStorage` next to the
  token. When Murat adds the endpoint (WBS-1.1), replace `readStoredUser()` in
  `src/auth/AuthProvider.tsx` with a fetch.
- `openapi.yaml` (WBS-13.4) is not in the repository, so DTO types in `src/api/types.ts` are written
  by hand. Once the contract is merged, module types should be generated from it.
- Logout is client-side only (the token is dropped); there is no token revocation endpoint.
