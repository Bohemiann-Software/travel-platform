import { Link } from 'react-router-dom'
import { EmptyState, PageHeader } from '../components'

/** 404 for unknown routes. */
export function NotFoundPage() {
  return (
    <>
      <PageHeader title="Page not found" />
      <EmptyState
        title="This page does not exist"
        description="The link may be out of date."
        action={<Link to="/">Back to the home page</Link>}
      />
    </>
  )
}

/** 403 for a logged-in user without the required role (FR-36). */
export function ForbiddenPage() {
  return (
    <>
      <PageHeader title="Access denied" />
      <EmptyState
        title="You do not have permission to open this page"
        description="Admin pages are available to accounts with the ADMIN role."
        action={<Link to="/">Back to the home page</Link>}
      />
    </>
  )
}
