import { SearchPage } from './pages/search/SearchPage'
import { Route, Routes } from 'react-router-dom'
import { AdminLayout, AppLayout } from './components'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { RoleRoute } from './auth/RoleRoute'
import { FlightComparePage } from './pages/flights/FlightComparePage'
import { FlightDetailPage } from './pages/flights/FlightDetailPage'
import { FlightSearchPage } from './pages/flights/FlightSearchPage'
import { HomeRoute } from './pages/HomeRoute'
import { HotelComparePage } from './pages/hotels/HotelComparePage'
import { HotelDetailPage } from './pages/hotels/HotelDetailPage'
import { HotelSearchPage } from './pages/hotels/HotelSearchPage'
import { LoginPage } from './pages/LoginPage'
import { RegisterPage } from './pages/RegisterPage'
import { ForbiddenPage, NotFoundPage } from './pages/StatusPages'
import {
  BookingDetailPage,
  BookingsPage,
  SummaryPage,
  PlannerPage,
  MyPackagesPage,
  SavedPackagePage,
  CheckoutPage,
  ForgotPasswordPage,
  MockPaymentPage,
  PackageDetailPage,
  PackageListPage,
  PaymentResultPage,
  ProfilePage,
  ResetPasswordPage,
  TripPlannerPage,
  TripPrintPage,
  TripsPage,
} from './pages/module-pages'
import {
  AdminActivitiesPage,
  AdminBookingsPage,
  AdminSlidesPage,
  AdminDashboardPage,
  AdminPackagesPage,
  AdminReviewsPage,
  AdminUsersPage,
} from './pages/admin/admin-pages'

/**
 * Route map of the whole application (docs/ui/ui-design_v1.0.md section 4.1).
 * Public routes are open to guests, ProtectedRoute needs a token and
 * RoleRoute needs the ADMIN role (FR-06, FR-32).
 */
export function AppRoutes() {
  return (
    <Routes>
      <Route element={<AppLayout />}>
        {/* public */}
        <Route path="/" element={<HomeRoute />} />
        <Route path="/search" element={<SearchPage />} />
        <Route path="/flights" element={<FlightSearchPage />} />
        <Route path="/flights/compare" element={<FlightComparePage />} />
        <Route path="/flights/:offerId" element={<FlightDetailPage />} />
        <Route path="/hotels" element={<HotelSearchPage />} />
        <Route path="/hotels/compare" element={<HotelComparePage />} />
        {/* a provider hotel is identified by source + the provider's own id;
            the local numeric id only exists once the hotel is stored */}
        <Route path="/hotels/:source/:externalId" element={<HotelDetailPage />} />
        <Route path="/packages" element={<PackageListPage />} />
        <Route path="/packages/:packageId" element={<PackageDetailPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/forbidden" element={<ForbiddenPage />} />
        {/* stands in for the gateway's own page while the backend runs the mock gateway */}
        <Route path="/mock-payment/:token" element={<MockPaymentPage />} />

        {/* traveller only */}
        <Route element={<ProtectedRoute />}>
          <Route path="/plan" element={<PlannerPage />} />
          <Route path="/my-packages" element={<MyPackagesPage />} />
          <Route path="/my-packages/:packageId" element={<SavedPackagePage />} />
          <Route path="/summary" element={<SummaryPage />} />
          <Route path="/trips" element={<TripsPage />} />
          <Route path="/trips/:tripId" element={<TripPlannerPage />} />
          <Route path="/trips/:tripId/print" element={<TripPrintPage />} />
          <Route path="/checkout/:bookingId" element={<CheckoutPage />} />
          <Route path="/payment-result" element={<PaymentResultPage />} />
          <Route path="/bookings" element={<BookingsPage />} />
          <Route path="/bookings/:bookingId" element={<BookingDetailPage />} />
          <Route path="/profile" element={<ProfilePage />} />
        </Route>

        <Route path="*" element={<NotFoundPage />} />
      </Route>

      {/*
        Admin only. The design flow gives the admin its own screen with a dark
        rail instead of the traveller navbar, so this branch sits beside
        AppLayout rather than inside it (AdminLayout brings its own main).
      */}
      <Route element={<RoleRoute role="ADMIN" />}>
        <Route path="/admin" element={<AdminLayout />}>
          <Route index element={<AdminDashboardPage />} />
          <Route path="users" element={<AdminUsersPage />} />
          <Route path="bookings" element={<AdminBookingsPage />} />
          <Route path="packages" element={<AdminPackagesPage />} />
          <Route path="activities" element={<AdminActivitiesPage />} />
          <Route path="reviews" element={<AdminReviewsPage />} />
          <Route path="slides" element={<AdminSlidesPage />} />
        </Route>
      </Route>
    </Routes>
  )
}
