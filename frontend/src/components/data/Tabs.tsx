import { useRef } from 'react'

/**
 * Tab strip for detail pages (rooms, amenities, description, reviews).
 *
 * Follows the keyboard pattern people expect from tabs: only the active tab is
 * in the tab order, the arrow keys move between tabs, Home and End jump to the
 * ends (UI design v1.0, principle 6).
 */
export function Tabs({
  items,
  active,
  onChange,
  label = 'Sections',
}: {
  items: { id: string; label: string }[]
  active: string
  onChange: (id: string) => void
  label?: string
}) {
  const stripRef = useRef<HTMLDivElement>(null)

  const focusTab = (index: number) => {
    const next = items[(index + items.length) % items.length]
    if (!next) return
    onChange(next.id)
    const button = stripRef.current?.querySelector<HTMLButtonElement>(`#tab-${next.id}`)
    button?.focus()
  }

  const onKeyDown = (event: React.KeyboardEvent<HTMLDivElement>) => {
    const current = items.findIndex((item) => item.id === active)
    if (current < 0) return

    switch (event.key) {
      case 'ArrowRight':
      case 'ArrowDown':
        event.preventDefault()
        focusTab(current + 1)
        break
      case 'ArrowLeft':
      case 'ArrowUp':
        event.preventDefault()
        focusTab(current - 1)
        break
      case 'Home':
        event.preventDefault()
        focusTab(0)
        break
      case 'End':
        event.preventDefault()
        focusTab(items.length - 1)
        break
      default:
        break
    }
  }

  return (
    <div className="tabs" role="tablist" aria-label={label} ref={stripRef} onKeyDown={onKeyDown}>
      {items.map((item) => {
        const selected = item.id === active
        return (
          <button
            key={item.id}
            type="button"
            role="tab"
            id={`tab-${item.id}`}
            aria-selected={selected}
            aria-controls={`panel-${item.id}`}
            tabIndex={selected ? 0 : -1}
            className="tabs__tab"
            onClick={() => onChange(item.id)}
          >
            {item.label}
          </button>
        )
      })}
    </div>
  )
}
