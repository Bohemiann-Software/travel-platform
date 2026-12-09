import { useEffect, useId, useState, type ReactNode } from 'react'
import { Button } from '../form/Button'

/**
 * Two-column frame for the three search pages.
 *
 * From 1024px the filters are a rail on the left and the results sit on the
 * right. Below 768px the filters are a full-screen drawer behind a "Filters"
 * button (UI design v1.0, section 5), because a long filter panel above the
 * results pushes every result off a phone screen.
 *
 * The same markup serves both: the button and the close action only exist on
 * small screens, and Escape closes the drawer.
 */
export function SearchLayout({
  filters,
  children,
  filtersLabel = 'Filters',
}: {
  filters: ReactNode
  children: ReactNode
  filtersLabel?: string
}) {
  const panelId = useId()
  const [open, setOpen] = useState(false)

  useEffect(() => {
    if (!open) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false)
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [open])

  return (
    <div className="search-layout">
      <div className="search-layout__bar">
        <Button
          variant="secondary"
          size="sm"
          aria-expanded={open}
          aria-controls={panelId}
          onClick={() => setOpen((current) => !current)}
        >
          {filtersLabel}
        </Button>
      </div>

      <div
        id={panelId}
        className={`search-layout__filters${open ? ' search-layout__filters--open' : ''}`}
      >
        {filters}
        <div className="search-layout__drawer-actions">
          <Button size="sm" block onClick={() => setOpen(false)}>
            Show results
          </Button>
        </div>
      </div>

      <div className="search-layout__results">{children}</div>
    </div>
  )
}
