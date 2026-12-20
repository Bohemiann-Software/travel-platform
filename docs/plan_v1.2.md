# Shahrud — Project Plan v1.2

**Date:** 2026-12-20  
**Group:** Bohemian Software  
**Baseline:** [Project Plan v1.1](plan_v1.1.pdf)

## Status and how to read this revision

This is a revision supplement to the v1.1 plan, not a reconstruction of its PDF. Read both together: this document supersedes the specific scope and implementation assumptions below; all other WBS entries, task and deliverable identifiers, estimates, assignments, schedules, risks and course milestones remain as recorded in v1.1 until the team approves a further revision. The original PDF is retained. No completion status or new deadlines are asserted by this update.

## Changes since v1.1

| Area | Updated scope or current implementation |
| --- | --- |
| Product | The platform name is **Shahrud**; Bohemian Software remains the project group. |
| T-02, T-03 — Search | Flight and hotel providers are configurable, including mock providers. Current integrations include Duffel and LiteAPI; provider availability and live-data behavior depend on configuration. |
| T-04 / D-04 — Packages | Admins manage packages with departure dates and capacity, ordered flight, hotel and activity entries, cover image, day text, places and photos. The hotel picker searches by city, dates and occupancy. Packages can be featured or discounted, and travelers can filter by starting country. Public results require an active package with a future departure. |
| T-05 / D-05 — Itineraries | Travelers can plan trips by day and attach or reorder items. A traveler-built saved package is browser-local, distinct from a server-stored trip; bookable itinerary parts may create separate bookings. |
| T-08 / D-08 — Admin | Admins can search users, deactivate or reactivate them, and permanently delete eligible non-admin users. Deletion is blocked for pending-payment or confirmed bookings. Trips, authored reviews, email records and reset tokens are removed; finished bookings remain detached. Admins can also manage landing slides. |
| T-10 / D-14 — Deployment | Frontend and backend are separate services; PostgreSQL is separately configured in deployment rather than assumed to be a container beside the backend. The checked-in Render configuration uses a free backend without a configured persistent disk for uploads. Uploaded pictures may therefore be lost on redeployment. |
| T-13 / D-13 — Data | Flyway migrations define the PostgreSQL schema. The updated [ER model](er/er-diagram_v1.4.md) records package content and account-deletion relationships and identifies logical links without database foreign keys. |
| T-14 / D-15 — Documentation | Current terminology and requirements are recorded in [Charter v1.2](charter_v1.2.md), [Glossary v1.3](glossary_v1.3.md), [Requirements Specification v1.2](requirements-spec-v1.2.md), and [Requirements Analysis](RequirementsAnalysis.md). The static OpenAPI file needs reconciliation with newer controllers. |

## Acceptance and outstanding verification

The v1.1 acceptance criteria remain goals, not a claim that the latest deployment has passed them. In particular:

1. Verify end-to-end search, package creation, booking and payment against the intended provider and gateway configurations.
2. Verify backup scheduling and a database restore; no successful restore is asserted here.
3. Decide and configure durable image storage before relying on uploaded images across deployments.
4. Reconcile the static OpenAPI contract with implemented endpoints.
5. Review the historical UI and ER illustrations before using them as current diagrams; the new ER source identifies which figures are historical.

These are verification items, not newly assigned work or revised estimates. Team approval is needed for changes to ownership, dates, workload or milestones.
