/**
 * Placeholder pages for the module routes.
 *
 * Every route of the application exists from the first day, so no member has
 * to invent a path or touch the router: replace the body of your page here
 * (or move it into its own file) when you implement your module activity.
 * The WBS id and owner of each page come from the project plan section 4.2 and
 * from docs/ui/ui-design_v1.0.md section 4.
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
        description="Figure 4 of the UI design: search bar, filter rail, result rows with price, stops and duration, compare bar and offer expiry warning."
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
        description="Shows airline, segments, times, baggage and the price of one offer (FR-10)."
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
        description="Figure 5 of the UI design: city and date search, filters for price, rating, stars, amenities and board type, sorting, comparison and paged results."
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
        description="Figure 6 of the UI design: gallery, summary card, room options with board type and cancellation policy, plus the review slot (WBS-12.2) and the recommendation slot (WBS-9.1)."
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
        description="Figure 7 of the UI design: search by destination or keyword, card grid, pagination, and the admin actions for ROLE_ADMIN (FR-18)."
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
        description="Figure 8 of the UI design: included flight text, hotels, activities, price per person, average rating, review slot and recommendation slot (FR-17)."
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
        description="Create, open and delete trips; a trip is visible only to its owner (FR-19, FR-22)."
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
        description="Figure 9 of the UI design: one column per day, typed items (FLIGHT, HOTEL, ACTIVITY) plus free text, reorder and remove (FR-20, FR-21)."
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
        description="Printable plan without navigation (FR-23). The navbar and footer are already hidden by the print styles in global.css."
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
        description="Figure 10 of the UI design: snapshot price summary, traveller details, hosted checkout redirect, and the return page that waits for the webhook to confirm the booking."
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
        description="Figure 11 of the UI design: status filter tabs, booking rows with StatusBadge, and the cancel action behind a ConfirmDialog (FR-28, FR-29)."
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
        description="Figure 14 of the UI design: profile form (FR-05), change password, and the travel preferences that feed the recommender (FR-42)."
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
        description="Figure 3 of the UI design: email field, confirmation message, then the second step where the user sets a new password through the link (FR-04)."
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
