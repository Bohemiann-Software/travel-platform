import type { ReactNode } from 'react'
import { useEffect } from 'react'
import { Link } from 'react-router-dom'
import { clearPlan } from '../plan/plan-store'

const stroke = {
  fill: 'none',
  stroke: 'currentColor',
  strokeWidth: 1.9,
  strokeLinecap: 'round' as const,
  strokeLinejoin: 'round' as const,
}

function Icon({ children, size = 30 }: { children: ReactNode; size?: number }) {
  return (
    <svg viewBox="0 0 24 24" width={size} height={size} aria-hidden="true" {...stroke}>
      {children}
    </svg>
  )
}

const PLANE = (
  <>
    <path d="M2.5 13.5 21 4l-4.5 16-5-6.5-3 3.5-.5-5.5z" />
    <path d="m11.5 13.5 9-9" />
  </>
)
const HOTEL = (
  <>
    <path d="M3 21V9l9-6 9 6v12" />
    <path d="M3 21h18" />
    <path d="M9 21v-6h6v6" />
    <path d="M9 11h.01M12 11h.01M15 11h.01" />
  </>
)
const PEN = (
  <>
    <path d="M4 20l1-4L17 4l3 3L8 19z" />
    <path d="m14 7 3 3" />
  </>
)
const TARGET = (
  <>
    <circle cx="12" cy="12" r="9" />
    <circle cx="12" cy="12" r="4.5" />
    <circle cx="12" cy="12" r="0.8" />
  </>
)

function Arrow({ size = 22 }: { size?: number }) {
  return (
    <svg viewBox="0 0 24 24" width={size} height={size} aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
      <path d="M5 12h14M13 6l6 6-6 6" />
    </svg>
  )
}

interface Option {
  id: string
  to: string
  title: string
  text: string
  steps: string[]
  icon: ReactNode
  tag?: string
}

const OPTIONS: Option[] = [
  {
    id: 'flight',
    to: '/flights',
    title: 'Flight only',
    text: 'Compare flights on a map and pick the one you like.',
    steps: ['Choose flight', 'Summary'],
    icon: <Icon>{PLANE}</Icon>,
  },
  {
    id: 'hotel',
    to: '/hotels',
    title: 'Hotel only',
    text: 'Browse stays on a map, open the details, then book.',
    steps: ['Choose hotel', 'Summary'],
    icon: <Icon>{HOTEL}</Icon>,
  },
  {
    id: 'both',
    to: '/flights?plan=both',
    title: 'Flight and hotel',
    text: 'Pick the flight first, then a hotel. The map shows how far it is from the airport.',
    steps: ['Choose flight', 'Choose hotel', 'Summary'],
    icon: (
      <span className="search-option__pair">
        <Icon size={22}>{PLANE}</Icon>
        <Icon size={22}>{HOTEL}</Icon>
      </span>
    ),
    tag: 'Flight + stay',
  },
  {
    id: 'own',
    to: '/plan',
    title: 'Make your own package',
    text: 'Put flights, stays and things to do together your way.',
    steps: ['Plan the days', 'Summary'],
    icon: <Icon>{PEN}</Icon>,
  },
  {
    id: 'existing',
    to: '/packages',
    title: 'Choose an existing package',
    text: 'Search the packages we have put together, filter by country, price and dates.',
    steps: ['Search packages', 'My trips'],
    icon: <Icon>{TARGET}</Icon>,
  },
]

/**
 * The search page: five ways to plan a trip. Flights and stays end in a summary.
 * Where to go, when and with whom is asked on the page each card opens.
 */
export function SearchPage() {
  // a new search starts a new plan
  useEffect(() => clearPlan(), [])
  return (
    <div className="search-home">
      <h1 className="search-home__title">Where to next?</h1>
      <p className="search-home__lead">Pick what you want to plan. Flights and stays end in a summary, where you pay now or later.</p>
      <ul className="search-options">
        {OPTIONS.map((option) => (
          <li key={option.id} className={`search-option search-option--${option.id}`}>
            <Link className="search-option__link" to={option.to}>
              {option.tag ? <span className="search-option__tag">{option.tag}</span> : null}
              <span className="search-option__icon">{option.icon}</span>
              <span className="search-option__title">{option.title}</span>
              <span className="search-option__text">{option.text}</span>
              <span className="search-option__flow" aria-label={`Steps: ${option.steps.join(', then ')}`}>
                {option.steps.map((step, index) => (
                  <span key={step} className="search-option__step-wrap" aria-hidden="true">
                    {index > 0 ? <Arrow size={14} /> : null}
                    <span className="search-option__step">{step}</span>
                  </span>
                ))}
              </span>
              <span className="search-option__go" aria-hidden="true">
                <Arrow />
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  )
}
