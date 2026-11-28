/** Tab strip for detail pages (rooms, amenities, description, reviews). */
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
  return (
    <div className="tabs" role="tablist" aria-label={label}>
      {items.map((item) => (
        <button
          key={item.id}
          type="button"
          role="tab"
          id={`tab-${item.id}`}
          aria-selected={item.id === active}
          aria-controls={`panel-${item.id}`}
          className="tabs__tab"
          onClick={() => onChange(item.id)}
        >
          {item.label}
        </button>
      ))}
    </div>
  )
}
