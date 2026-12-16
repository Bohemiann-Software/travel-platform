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

export { TripsPage } from './trips/TripsPage'
export { TripPlannerPage } from './trips/TripPlannerPage'
export { TripPrintPage } from './trips/TripPrintPage'
export { CheckoutPage } from './bookings/CheckoutPage'
export { BookingsPage } from './bookings/BookingsPage'
export { BookingDetailPage } from './bookings/BookingDetailPage'
export { PaymentResultPage } from './payments/PaymentResultPage'
export { MockPaymentPage } from './payments/MockPaymentPage'
export { ProfilePage } from './ProfilePage'
export { ForgotPasswordPage } from './ForgotPasswordPage'
export { ResetPasswordPage } from './ResetPasswordPage'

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
