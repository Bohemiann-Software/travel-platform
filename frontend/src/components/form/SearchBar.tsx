import type { FormEvent, ReactNode } from 'react'
import { Button } from './Button'

export interface SearchTab {
  id: string
  label: string
}

/**
 * Search panel used on the home page and on top of the three search pages.
 * The fields themselves are passed in by the module, so flights, hotels and
 * packages keep their own inputs inside one shared frame.
 */
export function SearchBar({
  tabs,
  activeTab,
  onTabChange,
  onSubmit,
  submitLabel = 'Search',
  children,
}: {
  tabs?: SearchTab[]
  activeTab?: string
  onTabChange?: (id: string) => void
  onSubmit: () => void
  submitLabel?: string
  children: ReactNode
}) {
  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    onSubmit()
  }

  return (
    <form className="search-bar" onSubmit={handleSubmit}>
      {tabs && tabs.length > 0 ? (
        <div className="search-bar__tabs" role="tablist" aria-label="Search type">
          {tabs.map((tab) => (
            <Button
              key={tab.id}
              role="tab"
              aria-selected={tab.id === activeTab}
              variant={tab.id === activeTab ? 'primary' : 'secondary'}
              size="sm"
              onClick={() => onTabChange?.(tab.id)}
            >
              {tab.label}
            </Button>
          ))}
        </div>
      ) : null}
      <div className="search-bar__fields">
        {children}
        <Button type="submit">{submitLabel}</Button>
      </div>
    </form>
  )
}
