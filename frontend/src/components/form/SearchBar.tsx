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
 *
 * `tone` picks between the two shapes the design flow uses: `panel` is the
 * bordered white box that sits on a page (screen 05), `band` is the yellow
 * strip under the title on the home page (screen 02), where the three search
 * types are underlined text rather than buttons.
 */
export function SearchBar({
  tabs,
  activeTab,
  onTabChange,
  onSubmit,
  submitLabel = 'Search',
  tone = 'panel',
  children,
}: {
  tabs?: SearchTab[]
  activeTab?: string
  onTabChange?: (id: string) => void
  onSubmit: () => void
  submitLabel?: string
  tone?: 'panel' | 'band'
  children: ReactNode
}) {
  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    onSubmit()
  }

  return (
    <form className={`search-bar search-bar--${tone}`} onSubmit={handleSubmit}>
      {tabs && tabs.length > 0 ? (
        <div className="search-bar__tabs" role="tablist" aria-label="Search type">
          {tabs.map((tab) =>
            tone === 'band' ? (
              <button
                key={tab.id}
                type="button"
                className="search-bar__tab"
                role="tab"
                aria-selected={tab.id === activeTab}
                onClick={() => onTabChange?.(tab.id)}
              >
                {tab.label}
              </button>
            ) : (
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
            ),
          )}
        </div>
      ) : null}
      <div className="search-bar__fields">
        {children}
        <Button type="submit" className="search-bar__submit">
          {submitLabel}
        </Button>
      </div>
    </form>
  )
}
