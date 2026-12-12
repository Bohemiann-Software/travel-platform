import './admin.css'
import { ModulePlaceholder } from '../../components'

export { AdminActivitiesPage } from './AdminActivitiesPage'
export { AdminBookingsPage } from './AdminBookingsPage'
export { AdminDashboardPage } from './AdminDashboardPage'
export { AdminReviewsPage } from './AdminReviewsPage'
export { AdminUsersPage } from './AdminAccountsPage'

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
