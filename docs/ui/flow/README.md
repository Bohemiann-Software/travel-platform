# Design flow — the screens this platform is built to look like

These are the screens of the team design flow ("Bohemia Travel Flow"), exported from the flow file
so that they live next to the code and can be opened without the original 4 MB document.

**They are the visual source of truth.** Where a screen here and a wireframe in
`docs/ui/ui-design_v1.0.md` disagree, the screen wins: the wireframes fix the layout and the
component inventory, the screens fix the look, the wording and the order of the information.

| Screen | File | Module / WBS | Owner |
| :-- | :-- | :-- | :-- |
| Login and register | `01-login-register.jpeg` | WBS-1.2 | Murat Toprak |
| Home and search | `02-home-and-search.jpeg` | WBS-13.6 | İnci Ganbarlı |
| Flight results | `03-flight-results.jpeg` | WBS-2.4 | Mehmet Berkay Balcı |
| **Hotel results** | `04-hotel-results.jpeg` | WBS-3.2 | İnci Ganbarlı |
| Packages list | `05-packages-list.jpeg` | WBS-4.2 | Cumali Sarı |
| Itinerary planner | `06-itinerary-planner.jpeg` | WBS-5.2 | Cumali Sarı |
| Compare flights | `07-compare-flights.jpeg` | WBS-2.4 | Mehmet Berkay Balcı |
| **Hotel detail** | `08-hotel-detail.jpeg` | WBS-3.2 | İnci Ganbarlı |
| **Compare hotels** | `09-compare-hotels.jpeg` | WBS-3.2 | İnci Ganbarlı |
| Package detail | `10-package-detail.jpeg` | WBS-4.2 | Cumali Sarı |
| Checkout | `11-checkout.jpeg` | WBS-6.2, 7.2 | Anıl Tevek |
| Receipt | `13-receipt.jpeg` | WBS-7.2 | Anıl Tevek |
| Confirmation email | `14-confirmation-email.jpeg` | WBS-11.1 | Deniz Sipahi |
| My bookings | `15-my-bookings.jpeg` | WBS-6.2 | Anıl Tevek |
| Cancel booking | `16-cancel-booking.jpeg` | WBS-6.2 | Anıl Tevek |
| Write a review | `17-write-a-review.jpeg` | WBS-12.2 | Mehmet Berkay Balcı |
| Admin overview | `18-admin-overview.jpeg` | WBS-8.2 | Deniz Sipahi |
| Admin bookings | `19-bookings.jpeg` | WBS-8.2 | Deniz Sipahi |
| Admin users | `20-users.jpeg` | WBS-8.2 | Deniz Sipahi |
| Admin offerings | `21-offerings.jpeg` | WBS-8.2 | Deniz Sipahi |
| Admin packages | `22-packages.jpeg` | WBS-4.1 | Cumali Sarı |
| Admin reviews | `23-reviews.jpeg` | WBS-8.2 | Deniz Sipahi |
| Booking detail | `24-booking-detail.jpeg` | WBS-6.2 | Anıl Tevek |
| Package edit | `25-package-edit.jpeg` | WBS-4.1 | Cumali Sarı |

## The paths the flow describes

**Find and choose.** From home a traveller searches flights, hotels or packages, or opens the
planner. Each path ends at checkout: pick a fare, book a room, book a package, or book the items
already planned.

**Pay and manage.** Checkout hands over to the payment gateway, where the card is entered off our
site. A failed or cancelled payment returns to checkout with the price hold kept. After payment the
booking becomes confirmed, a receipt and a confirmation email follow, and the booking appears in My
bookings, where it can be cancelled or reviewed after the stay.

**Agency admin.** The admin rail leads from the overview to five lists: bookings, users, offerings,
packages and reviews. A booking row opens a detail view; a package opens an edit form.

## What the screens need that the API does not return yet

Found while building the hotel screens. Each one is a decision for the module owner, not a defect.
Three of them were closed on 2026-12-01 and are struck through; the rest are open.

| The screen shows | We have | Needed from |
| :-- | :-- | :-- |
| ~~Distance from the centre and the district~~ | **closed**: the nearest landmark is named under the hotel title and the rest are listed, from the provider's own distances | hotels API (WBS-3.1) |
| ~~A photo gallery with "All 24 photos"~~ | **closed**: the provider gallery, three tiles and the count, with the provider caption as alt text | hotels API (WBS-3.1) |
| Room size, bed type ("18 m², balcony, queen bed") | room name and occupancy. **Checked on 2026-12-01 and not closable:** the rates response carries neither, and the room ids in the content response do not match the rate room ids, so the two cannot be joined reliably | provider, then hotels API |
| Sold-out rooms shown greyed out | only available rooms are returned by the provider | provider, then hotels API |
| ~~A description paragraph~~ | **closed**: the provider description, with its HTML stripped at the gateway so no third-party markup is rendered | hotels API (WBS-3.1) |
| Rating breakdown 5 to 1 with counts | an average and a count | reviews API (WBS-12.1) |
| "Reviews from completed bookings" count | the same count, once reviews exist | reviews API (WBS-12.1) |
| "We hold this price for 2 hours" | provider offers expire, we do not hold | booking API (WBS-6.1) decision |
| "Put it on day · Lisbon → Porto" on the booking box | trips exist, but nothing links a room to a day yet | itinerary API (WBS-5.1) |
