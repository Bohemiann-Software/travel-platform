/**
 * Admin placeholder pages (WBS-8.2, Deniz Sipahi).
 * The whole area is behind RoleRoute role="ADMIN" (FR-36).
 */
import { ModulePlaceholder } from '../../components'

export function AdminDashboardPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-8.2"
      owner="Deniz Sipahi"
      title="Dashboard and statistics"
      description="Figure 12 of the UI design: stat tiles for users, bookings and revenue, Chart.js charts and the latest bookings table (FR-41)."
      nextSteps={['Chart values must equal the database counts', 'Use the shared Table for the list']}
    />
  )
}

export function AdminUsersPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-8.2"
      owner="Deniz Sipahi"
      title="Users"
      description="Read-only list of registered users (FR-37) using the shared Table and Pagination."
    />
  )
}

export function AdminBookingsPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-8.2"
      owner="Deniz Sipahi"
      title="Bookings"
      description="All bookings with their statuses, read-only; an admin cannot cancel a booking (FR-38, FR-29)."
    />
  )
}

export function AdminPackagesPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-4.1"
      owner="Cumali Sarı"
      title="Package management"
      description="Create, edit and delete packages (FR-18). Deletion goes through ConfirmDialog."
    />
  )
}

export function AdminActivitiesPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-8.2"
      owner="Deniz Sipahi"
      title="Activity catalog"
      description="Add, edit and delete locally managed offerings (FR-39)."
    />
  )
}

export function AdminReviewsPage() {
  return (
    <ModulePlaceholder
      wbs="WBS-8.2"
      owner="Deniz Sipahi"
      title="Review moderation"
      description="Figure 13 of the UI design: filterable review table and the delete action (PUBLISHED to DELETED, FR-40) behind a ConfirmDialog."
    />
  )
}
