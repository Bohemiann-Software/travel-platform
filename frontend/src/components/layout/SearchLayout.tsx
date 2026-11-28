import type { ReactNode } from 'react'

/**
 * Two-column frame for the three search pages: filter rail on the left from
 * 1024px up, results on the right; stacked below that width.
 */
export function SearchLayout({ filters, children }: { filters: ReactNode; children: ReactNode }) {
  return (
    <div className="search-layout">
      {filters}
      <div>{children}</div>
    </div>
  )
}
