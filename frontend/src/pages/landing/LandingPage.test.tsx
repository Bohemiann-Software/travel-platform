import { fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { LandingPage } from './LandingPage'

function stubPackages(items: unknown[]) {
  vi.stubGlobal(
    'fetch',
    vi.fn(() =>
      Promise.resolve(
        new Response(JSON.stringify({ success: true, message: 'Success', data: items }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        }),
      ),
    ),
  )
}

/** Answers the slides and the packages separately; `slides: null` makes the slides request fail. */
function stubSite(options: { packages?: unknown[]; slides: unknown[] | null }) {
  vi.stubGlobal(
    'fetch',
    vi.fn((input: RequestInfo | URL) => {
      const url = String(input)
      const json = (data: unknown, status = 200) =>
        Promise.resolve(
          new Response(JSON.stringify({ success: status === 200, message: 'x', data }), {
            status,
            headers: { 'Content-Type': 'application/json' },
          }),
        )
      if (url.includes('/landing/slides')) return options.slides === null ? json(null, 500) : json(options.slides)
      return json(options.packages ?? [])
    }),
  )
}

const writtenSlide = (id: number, title: string) => ({
  id,
  badge: null,
  title,
  body: 'text',
  imageUrl: '/landing/lisbon.jpg',
  imageAlt: null,
  ctaLabel: null,
  ctaLink: null,
  displayOrder: id,
  active: true,
})

const lisbon = {
  id: 7,
  title: 'Lisbon in four days',
  destination: 'Lisbon',
  description: '',
  durationDays: 4,
  pricePerPerson: 420,
  currency: 'EUR',
  flights: [{ flightId: 'F1' }],
  hotels: [{ hotelId: 1, name: 'Alfama Stay', nights: 3 }],
  activities: [{ name: 'Tram 28' }],
}

function renderLanding() {
  return render(
    <MemoryRouter>
      <LandingPage />
    </MemoryRouter>,
  )
}

describe('LandingPage', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('shows a package from the API with what it includes', async () => {
    stubPackages([lisbon])
    renderLanding()
    const link = await screen.findByRole('link', { name: /Lisbon in four days/ })
    expect(link).toHaveAttribute('href', '/packages/7')
    expect(within(link).getByText(/3 nights/)).toBeInTheDocument()
    expect(within(link).getByText(/Flight · Hotel · 1 thing to do/)).toBeInTheDocument()
  })

  it('puts discounted packages in a row of their own above the others', async () => {
    stubPackages([lisbon, { ...lisbon, id: 8, title: 'Cairo deal', destination: 'Cairo', discountPercent: 20 }])
    renderLanding()
    const deals = await screen.findByRole('heading', { name: 'Packages on sale' })
    const others = screen.getByRole('heading', { name: /Packages to go to/ })
    expect(deals.compareDocumentPosition(others) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(screen.getByText('20% off')).toBeInTheDocument()
  })

  it('leaves the packages section out when no package is on sale', async () => {
    stubPackages([])
    renderLanding()
    await screen.findByRole('heading', { name: 'Ready to go somewhere?' })
    expect(screen.queryByRole('heading', { name: /Packages to go to/ })).not.toBeInTheDocument()
  })

  it('sends a visitor to log in from the band under the photos', () => {
    stubPackages([])
    renderLanding()
    for (const link of screen.getAllByRole('link', { name: /^Log in/ })) {
      expect(link).toHaveAttribute('href', '/login')
    }
    expect(screen.queryByRole('button', { name: /pause slides/i })).not.toBeInTheDocument()
  })

  it('moves between slides with the arrows and the dots', async () => {
    stubSite({
      slides: [writtenSlide(1, 'First stop'), writtenSlide(2, 'Second stop'), writtenSlide(3, 'Third stop')],
    })
    renderLanding()
    const slides = () => document.querySelectorAll('.hero-slide.is-active')
    await screen.findByRole('button', { name: 'Next slide' })
    expect(slides()).toHaveLength(1)
    expect(slides()[0]).toHaveTextContent('First stop')
    fireEvent.click(screen.getByRole('button', { name: 'Next slide' }))
    expect(slides()[0]).toHaveTextContent('Second stop')
    fireEvent.click(screen.getByRole('button', { name: 'Previous slide' }))
    fireEvent.click(screen.getByRole('button', { name: 'Previous slide' }))
    expect(slides()[0]).toHaveTextContent('Third stop')
  })

  it('shows the built-in slides when the written ones cannot be loaded', async () => {
    stubSite({ slides: null })
    renderLanding()
    expect(await screen.findByText('Book the flight and the hotel in one go')).toBeInTheDocument()
  })

  it('shows a plain welcome, not the built-in slides, when an admin removed every slide', async () => {
    stubSite({ slides: [] })
    renderLanding()
    await screen.findByRole('link', { name: 'See the packages' })
    expect(screen.queryByText('Book the flight and the hotel in one go')).not.toBeInTheDocument()
  })

  it('shows first the packages that start in the chosen country', async () => {
    window.localStorage.setItem('travel-platform.origin-country', 'FR')
    stubSite({
      slides: [],
      packages: [
        { ...lisbon, id: 1, title: 'From Istanbul', originCountryCode: 'TR' },
        { ...lisbon, id: 2, title: 'From Paris', originCountryCode: 'FR' },
      ],
    })
    renderLanding()
    expect(await screen.findByRole('link', { name: /From Paris/ })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /From Istanbul/ })).not.toBeInTheDocument()
    expect(screen.getByLabelText('I travel from')).toHaveValue('FR')
    window.localStorage.removeItem('travel-platform.origin-country')
  })

  it('says so and shows every package when no package starts in the chosen country', async () => {
    window.localStorage.setItem('travel-platform.origin-country', 'DE')
    stubSite({ slides: [], packages: [{ ...lisbon, originCountryCode: 'TR' }] })
    renderLanding()
    expect(await screen.findByRole('link', { name: /Lisbon in four days/ })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('No package starts in Germany yet')
    window.localStorage.removeItem('travel-platform.origin-country')
  })
})
