/**
 * Admin placeholder pages (WBS-8.2, Deniz Sipahi).
 * The whole area is behind RoleRoute role="ADMIN" (FR-32), and every page
 * names the screen of the design flow it has to look like.
 */
import { ModulePlaceholder } from '../../components'

export function AdminDashboardPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-8.2"
      owner="Deniz Sipahi"
      title="Overview"
      description="Five figures across the top (bookings, revenue, new users, cancellations, reviews to check), a bar chart of the last fourteen days, the reviews waiting for a decision and the latest bookings (FR-37)."
      screen="18-admin-overview.jpeg"
      nextSteps={[
        'Use the shared StatCard for the five figures',
        'Chart values must equal the database counts',
        'Use the shared Table for the latest bookings',
      ]}
    />
  )
}

export function AdminUsersPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-8.2"
      owner="Deniz Sipahi"
      title="Users"
      description="Read-only list of registered users with their role, booking count and status (FR-33), using the shared Table and Pagination."
      screen="20-users.jpeg"
    />
  )
}

export function AdminBookingsPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-8.2"
      owner="Deniz Sipahi"
      title="Bookings"
      description="All bookings with their statuses and a detail view per reference (FR-34). An admin cannot cancel a traveller booking from the list (FR-25)."
      screen="19-bookings.jpeg"
      nextSteps={[
        'The detail screen is 24-booking-detail.jpeg',
        'Status colours come from the shared StatusBadge, never from a local map',
      ]}
    />
  )
}

export function AdminPackagesPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-4.1"
      owner="Cumali Sarı"
      title="Package management"
      description="Create, edit and delete packages with their departures and the items of each day (FR-15). Deletion goes through ConfirmDialog."
      screen="22-packages.jpeg"
      nextSteps={['The edit screen is 25-package-edit.jpeg']}
    />
  )
}

export function AdminActivitiesPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-8.2"
      owner="Deniz Sipahi"
      title="Offerings"
      description="The flights, hotels and activities travellers can find: which came from the travel API and which were added by hand, and whether each one is shown (FR-35)."
      screen="21-offerings.jpeg"
    />
  )
}

export function AdminReviewsPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-8.2"
      owner="Deniz Sipahi"
      title="Reviews to check"
      description="Reported reviews, newest first, with Delete and Keep on each one (PUBLISHED to DELETED, FR-36). Deleting goes through ConfirmDialog."
      screen="23-reviews.jpeg"
      nextSteps={['The three counts above the list use the shared SegmentedTabs']}
    />
  )
}
