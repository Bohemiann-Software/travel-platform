/**
 * Placeholder pages for the module routes.
 *
 * Every route of the application exists from the first day, so no member has
 * to invent a path or touch the router: replace the body of your page here
 * (or move it into its own file) when you implement your module activity.
 * The WBS id and owner of each page come from the project plan section 4.2 and
 * from docs/ui/ui-design_v1.0.md section 4. `screen` names the picture in
 * docs/ui/flow that the page has to look like, so the brief for a page is one
 * file name long.
 */
import { ModulePlaceholder, PageHeader } from '../components'

export function FlightSearchPage() {
  return (
    <>
      <PageHeader title="Flights" subtitle="Search, filter and compare flight offers" />
      <ModulePlaceholder
        wbs="WBS-2.4"
        owner="Mehmet Berkay Balcı"
        title="Flight search and detail pages"
        description="Design flow screen 03: the yellow route band, the filter rail, result rows with departure, route, arrival, carrier and fare, and the compare bar that follows the page."
        screen="03-flight-results.jpeg"
        nextSteps={[
          'Use SearchLayout + FilterPanel + ResultList + Card + PriceTag',
          'Duffel returns local airport times without an offset: show them as local times',
          'Offers expire 30 minutes after creation: show the remaining time with a Badge',
        ]}
      />
    </>
  )
}

export function FlightDetailPage() {
  return (
    <>
      <PageHeader title="Flight offer" subtitle="Segments, baggage and conditions" />
      <ModulePlaceholder
        wbs="WBS-2.4"
        owner="Mehmet Berkay Balcı"
        title="Flight detail page"
        description="Shows airline, segments, times, baggage and the price of one offer, and compares two of them side by side with the better value in each row highlighted (FR-09)."
        screen="07-compare-flights.jpeg"
      />
    </>
  )
}

export function HotelSearchPage() {
  return (
    <>
      <PageHeader title="Hotels" subtitle="Search by city and dates, filter and compare" />
      <ModulePlaceholder
        wbs="WBS-3.2"
        owner="İnci Ganbarlı"
        title="Hotel search page"
        description="Design flow screen 04: the stay band, filters for price, rating, stars, amenities and board type, sort tabs, comparison and paged results."
        screen="04-hotel-results.jpeg"
        nextSteps={[
          'Backend: GET /api/v1/hotels/search (WBS-3.1)',
          'Our average rating and the provider rating are labelled separately',
          'Filter amenity codes come from AMENITY_CODES in src/api/types.ts',
        ]}
      />
    </>
  )
}

export function HotelDetailPage() {
  return (
    <>
      <PageHeader title="Hotel" subtitle="Rooms, amenities, reviews and recommendations" />
      <ModulePlaceholder
        wbs="WBS-3.2"
        owner="İnci Ganbarlı"
        title="Hotel detail page"
        description="Design flow screen 08: gallery, amenities, room options with board type and cancellation policy, the booking rail, plus the review slot (WBS-12.2) and the recommendation slot (WBS-9.1)."
        screen="08-hotel-detail.jpeg"
      />
    </>
  )
}

export function PackageListPage() {
  return (
    <>
      <PageHeader title="Travel packages" subtitle="Ready-made trips you can book in one step" />
      <ModulePlaceholder
        wbs="WBS-4.2"
        owner="Cumali Sarı"
        title="Package browse and search"
        description="Design flow screen 05: the filter row, then one table of packages with what each includes, its nights, next departure, rating and price from (FR-14, FR-15)."
        screen="05-packages-list.jpeg"
      />
    </>
  )
}

export function PackageDetailPage() {
  return (
    <>
      <PageHeader title="Package" subtitle="Flights, hotels, activities and price" />
      <ModulePlaceholder
        wbs="WBS-4.2"
        owner="Cumali Sarı"
        title="Package detail page"
        description="Design flow screen 10: what is included day by day, what is not, the reviews, and the booking rail with the departure, the travellers and the total (FR-14)."
        screen="10-package-detail.jpeg"
      />
    </>
  )
}

export function TripsPage() {
  return (
    <>
      <PageHeader title="My trips" subtitle="Your own day-by-day plans" />
      <ModulePlaceholder
        wbs="WBS-5.2"
        owner="Cumali Sarı"
        title="Trip list"
        description="Create, open and delete trips; a trip is visible only to its owner (FR-16, FR-18)."
        screen="06-itinerary-planner.jpeg"
      />
    </>
  )
}

export function TripPlannerPage() {
  return (
    <>
      <PageHeader title="Trip planner" subtitle="Days, items and notes" />
      <ModulePlaceholder
        wbs="WBS-5.2"
        owner="Cumali Sarı"
        title="Day-by-day planner"
        description="Design flow screen 06: the day strip, a timeline with the time gutter and typed items (FLIGHT, HOTEL, ACTIVITY) each carrying a status, the trip cost card and the suggestion rail (FR-16, FR-17)."
        screen="06-itinerary-planner.jpeg"
      />
    </>
  )
}

export function TripPrintPage() {
  return (
    <>
      <h1>Trip plan</h1>
      <ModulePlaceholder
        wbs="WBS-5.2"
        owner="Cumali Sarı"
        title="Print view"
        description="Printable plan without navigation (FR-19). The navbar and footer are already hidden by the print styles in global.css."
      />
    </>
  )
}

export function CheckoutPage() {
  return (
    <>
      <PageHeader title="Checkout" subtitle="Review, traveller details and payment" />
      <ModulePlaceholder
        wbs="WBS-6.2 / WBS-7.2"
        owner="Anıl Tevek"
        title="Booking summary and payment"
        description="Design flow screen 11: the four steps, who is staying, how payment works, and the booking rail with the held price and the one dark action. The receipt that follows is screen 13."
        screen="11-checkout.jpeg"
        nextSteps={[
          'Use Steps for the four checkout stages',
          'Card data never reaches our servers (hosted checkout)',
          'Expired offer: ask the user to search again instead of re-pricing silently',
        ]}
      />
    </>
  )
}

export function BookingsPage() {
  return (
    <>
      <PageHeader title="My bookings" subtitle="Status, details and cancellation" />
      <ModulePlaceholder
        wbs="WBS-6.2"
        owner="Anıl Tevek"
        title="Booking list"
        description="Design flow screen 15: the filter chips with their counts, one table of bookings with reference, status and amount, and the actions each status allows (FR-24, FR-25). Cancelling is screen 16, reviewing is screen 17."
        screen="15-my-bookings.jpeg"
      />
    </>
  )
}

export function BookingDetailPage() {
  return (
    <>
      <PageHeader title="Booking" subtitle="Snapshot, status history and actions" />
      <ModulePlaceholder
        wbs="WBS-6.2"
        owner="Anıl Tevek"
        title="Booking detail page"
        description="Shows the booking number, the price snapshot, the payment status and the allowed actions for the current status."
        screen="13-receipt.jpeg"
      />
    </>
  )
}

export function ProfilePage() {
  return (
    <>
      <PageHeader title="My profile" subtitle="Account data and travel preferences" />
      <ModulePlaceholder
        wbs="WBS-1.2 / WBS-9.1"
        owner="Murat Toprak / Deniz Sipahi"
        title="Profile and preferences"
        description="Figure 14 of the UI design: profile form (FR-05), change password, and the travel preferences that feed the recommender (FR-38)."
      />
    </>
  )
}

export function ForgotPasswordPage() {
  return (
    <>
      <PageHeader title="Reset password" subtitle="We email you a reset link" />
      <ModulePlaceholder
        wbs="WBS-1.2"
        owner="Murat Toprak"
        title="Password reset request"
        description="The same two-card frame as signing in: email field, confirmation message, then the second step where the user sets a new password through the link (FR-04)."
        screen="01-login-register.jpeg"
      />
    </>
  )
}

export function ResetPasswordPage() {
  return (
    <>
      <PageHeader title="Set a new password" subtitle="From the link in your email" />
      <ModulePlaceholder
        wbs="WBS-1.2"
        owner="Murat Toprak"
        title="Password reset confirmation"
        description="Reads the token from the query string and sends it with the new password (FR-04)."
      />
    </>
  )
}
