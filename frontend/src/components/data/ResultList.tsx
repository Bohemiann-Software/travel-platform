import type { ReactNode } from 'react'
import { EmptyState } from './EmptyState'
import { ErrorMessage } from './ErrorMessage'
import { Skeleton } from './Skeleton'

/**
 * Shared loading / error / empty / data handling for every search result list
 * (flights, hotels, packages). Module developers only provide `renderItem`,
 * so the four states look the same across the platform.
 *
 * The toolbar is a live region: when a filter changes the result count is
 * announced, which is the only way a screen reader user learns that the list
 * below has changed (UI design v1.0, principle 6).
 */
export function ResultList<T>({
  items,
  renderItem,
  keyOf,
  loading = false,
  error = null,
  onRetry,
  toolbar,
  emptyTitle = 'No results',
  emptyDescription = 'Try different dates or fewer filters.',
}: {
  items: T[]
  renderItem: (item: T) => ReactNode
  keyOf: (item: T) => string | number
  loading?: boolean
  error?: string | null
  onRetry?: () => void
  toolbar?: ReactNode
  emptyTitle?: string
  emptyDescription?: string
}) {
  const showEmpty = !loading && !error && items.length === 0
  const showItems = !loading && !error && items.length > 0

  return (
    <div className="result-list">
      {toolbar ? (
        <div className="result-list__toolbar" role="status" aria-live="polite">
          {toolbar}
        </div>
      ) : null}
      {error ? <ErrorMessage message={error} onRetry={onRetry} /> : null}
      {loading && !error ? (
        <>
          <Skeleton lines={4} height={18} />
          <Skeleton lines={4} height={18} />
        </>
      ) : null}
      {showEmpty ? <EmptyState title={emptyTitle} description={emptyDescription} /> : null}
      {showItems ? items.map((item) => <div key={keyOf(item)}>{renderItem(item)}</div>) : null}
    </div>
  )
}
