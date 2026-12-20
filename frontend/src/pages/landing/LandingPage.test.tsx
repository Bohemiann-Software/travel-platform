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

  it('moves between slides with the arrows and the dots', () => {
    stubPackages([])
    renderLanding()
    const slides = () => document.querySelectorAll('.hero-slide.is-active')
    expect(slides()).toHaveLength(1)
    expect(slides()[0]).toHaveTextContent('Book the flight and the hotel in one go')
    fireEvent.click(screen.getByRole('button', { name: 'Next slide' }))
    expect(slides()[0]).toHaveTextContent('Istanbul in a long weekend')
    fireEvent.click(screen.getByRole('button', { name: 'Previous slide' }))
    fireEvent.click(screen.getByRole('button', { name: 'Previous slide' }))
    expect(slides()[0]).toHaveTextContent('Lisbon, planned for you')
  })
})
