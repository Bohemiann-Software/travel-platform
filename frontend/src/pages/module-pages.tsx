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
import { PackageDetailPage as PackageDetails } from './packages/PackageDetailPage'
import { PackageListPage as PackageCatalog } from './packages/PackageListPage'
import { Recommendations } from './recommendations/Recommendations'

export function PackageListPage() {
  return (
    <>
      <PackageCatalog />
      <Recommendations catalog="packages" />
    </>
  )
}

export function PackageDetailPage() {
  return (
    <>
      <PackageDetails />
      <Recommendations catalog="packages" />
    </>
  )
}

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
export { SummaryPage } from './plan/SummaryPage'
export { PlannerPage } from './plan/PlannerPage'
export { MyPackagesPage } from './plan/MyPackagesPage'
export { SavedPackagePage } from './plan/SavedPackagePage'
