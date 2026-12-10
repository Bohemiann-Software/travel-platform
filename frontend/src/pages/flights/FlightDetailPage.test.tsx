import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { FlightDetailPage } from './FlightDetailPage'
import { jsonResponse, offer } from './test-data'

function renderPage(url = '/flights/off_1?origin=IST&destination=LHR&departureDate=2027-01-10&adults=2&children=1') {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/flights/:offerId" element={<FlightDetailPage />} />
            <Route path="/flights" element={<p>results</p>} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('FlightDetailPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.useRealTimers()
  })

  it('asks the backend for the offer with the passengers of the search', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(offer()))
    vi.stubGlobal('fetch', fetchMock)

    renderPage()
    await screen.findByRole('heading', { name: 'Turkish Airlines' })

    const url = new URL(fetchMock.mock.calls[0][0] as string)
    expect(url.pathname).toMatch(/\/flights\/offers\/off_1$/)
    expect(url.searchParams.get('adults')).toBe('2')
    expect(url.searchParams.get('children')).toBe('1')
    expect(url.searchParams.get('infants')).toBe('0')
  })

  it('shows segments in airport-local times, baggage, conditions and the total', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(offer())))

    renderPage()

    expect(await screen.findByText(/Turkish Airlines TK 1979/)).toBeInTheDocument()
    expect(screen.getByText(/08:30 IST → 09:05 LHR/)).toBeInTheDocument()
    expect(screen.getByText(/Airbus A321/)).toBeInTheDocument()
    expect(screen.getByText('Checked bag').nextElementSibling).toHaveTextContent('1 included')
    expect(screen.getByText('Changes').nextElementSibling).toHaveTextContent('fee')
    expect(screen.getByText('Refund').nextElementSibling).toHaveTextContent('not allowed')
    expect(screen.getByText(/total for 3 passengers/)).toBeInTheDocument()
    expect(screen.getByText('€400.00')).toBeInTheDocument()
  })

  it('shows how long the fare is still held', async () => {
    const soon = new Date(Date.now() + 20 * 60_000).toISOString()
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(offer({ expiresAt: soon }))))

    renderPage()

    expect(await screen.findByText(/Fare held for (19|20) min/)).toBeInTheDocument()
  })

  it('warns when the offer has expired', async () => {
    const past = new Date(Date.now() - 60_000).toISOString()
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(offer({ expiresAt: past }))))

    renderPage()

    expect(await screen.findByText(/Offer expired/)).toBeInTheDocument()
  })

  it('labels saved example fares', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(offer({ source: 'MOCK' }))))

    renderPage()

    expect(await screen.findByText('Saved example fare')).toBeInTheDocument()
  })

  it('offers a way back when the offer cannot be loaded', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(null, 404)))

    renderPage()

    expect(await screen.findByRole('link', { name: 'Back to flight results' })).toHaveAttribute(
      'href',
      expect.stringContaining('/flights?origin=IST'),
    )
  })
})
