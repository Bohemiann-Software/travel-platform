import { render, screen, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { FlightComparePage } from './FlightComparePage'
import { jsonResponse, offer } from './test-data'

const URL_TWO =
  '/flights/compare?ids=off_1,off_2&origin=IST&destination=LHR&departureDate=2027-01-10&adults=1'

function cheaperSlowerOffer() {
  const base = offer()
  return offer({
    offerId: 'off_2',
    airlineName: 'Pegasus',
    airlineCode: 'PC',
    pricePerPassenger: 150,
    totalAmount: 150,
    totalDurationMinutes: 420,
    stops: 1,
    conditions: { ...base.conditions!, checkedBags: 0 },
    slices: [
      {
        ...base.slices[0],
        durationMinutes: 420,
        stops: 1,
        stopAirports: ['SAW'],
        segments: [{ ...base.slices[0].segments[0], carrierCode: 'PC', flightNumber: '991', carrierName: 'Pegasus' }],
      },
    ],
  })
}

function renderPage(url = URL_TWO) {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/flights/compare" element={<FlightComparePage />} />
            <Route path="/flights" element={<p>results</p>} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('FlightComparePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('asks for at least two flights', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    renderPage('/flights/compare?ids=off_1')

    expect(await screen.findByText('Pick at least two flights to compare')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('fetches every chosen offer with the passengers of the search', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(offer()))
      .mockResolvedValueOnce(jsonResponse(cheaperSlowerOffer()))
    vi.stubGlobal('fetch', fetchMock)

    renderPage()
    await screen.findByRole('heading', { name: 'Compare flights' })
    await screen.findByText(/Option 2/)

    expect(fetchMock).toHaveBeenCalledTimes(2)
    const first = new URL(fetchMock.mock.calls[0][0] as string)
    expect(first.pathname).toMatch(/\/flights\/offers\/off_1$/)
    expect(first.searchParams.get('adults')).toBe('1')
  })

  it('highlights the better value in each row', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(jsonResponse(offer()))
        .mockResolvedValueOnce(jsonResponse(cheaperSlowerOffer())),
    )

    renderPage()
    await screen.findByText(/Option 2/)

    const cells = (label: string) => {
      const row = screen.getByRole('rowheader', { name: label }).closest('tr') as HTMLElement
      return within(row).getAllByRole('cell')
    }

    expect(cells('Fare per passenger')[1]).toHaveClass('is-better')
    expect(cells('Fare per passenger')[0]).not.toHaveClass('is-better')
    expect(cells('Travel time')[0]).toHaveClass('is-better')
    expect(cells('Stops')[0]).toHaveClass('is-better')
    expect(cells('Checked bag')[0]).toHaveClass('is-better')
    expect(screen.getByRole('button', { name: /Choose PC 991 · €150/ })).toBeInTheDocument()
  })

  it('says what a change and a refund cost, and marks the cheapest and fastest flight', async () => {
    const base = offer()
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(jsonResponse(offer()))
        .mockResolvedValueOnce(
          jsonResponse({
            ...cheaperSlowerOffer(),
            conditions: { ...base.conditions!, checkedBags: 0, refundAllowed: true, refundPenalty: 40 },
          }),
        ),
    )

    renderPage()
    await screen.findByText(/Option 2/)

    const cells = (label: string) => {
      const row = screen.getByRole('rowheader', { name: label }).closest('tr') as HTMLElement
      return within(row).getAllByRole('cell')
    }

    expect(cells('Changes')[0]).toHaveTextContent('allowed · fee €50')
    expect(cells('Refund')[0]).toHaveTextContent('not refundable')
    expect(cells('Refund')[1]).toHaveTextContent('refundable · fee €40')
    expect(cells('Refund')[1]).toHaveClass('is-better')
    expect(screen.getByText('Cheapest')).toBeInTheDocument()
    expect(screen.getByText('Fastest')).toBeInTheDocument()
  })

  it('shows an error with a way back when an offer cannot be loaded', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    renderPage()

    expect(await screen.findByRole('link', { name: 'Back to flight results' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})
