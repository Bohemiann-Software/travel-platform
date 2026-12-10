import type { ReactNode } from 'react'
import { Button } from '../form/Button'

/** Filter rail on search pages; stacks above the results on small screens. */
export function FilterPanel({
  title = 'Filters',
  onClear,
  children,
}: {
  title?: string
  onClear?: () => void
  children: ReactNode
}) {
  return (
    <aside className="filter-panel" aria-label={title}>
      <div className="filter-panel__header">
        <h2>{title}</h2>
        {onClear ? (
          <Button variant="ghost" size="sm" onClick={onClear}>
            Clear all
          </Button>
        ) : null}
      </div>
      {children}
    </aside>
  )
}
