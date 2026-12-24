import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '../../api/client'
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

function Where() {
  const location = useLocation()
  return <p data-testid="where">{`${location.pathname}${location.search}`}</p>
}

function renderPage(url = URL_TWO) {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/flights/compare" element={<FlightComparePage />} />
            <Route path="/flights" element={<p>results</p>} />
            <Route path="/checkout/:bookingId" element={<Where />} />
            <Route path="/bookings/:bookingId" element={<Where />} />
            <Route path="/login" element={<Where />} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('FlightComparePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    setToken(null)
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

  it('sends a guest to sign in and brings them back to the comparison', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValueOnce(jsonResponse(offer())).mockResolvedValueOnce(jsonResponse(cheaperSlowerOffer())),
    )

    renderPage()
    await userEvent.setup().click(await screen.findByRole('button', { name: /Choose PC 991/ }))

    expect(await screen.findByTestId('where')).toHaveTextContent('/login?next=%2Fflights%2Fcompare')
  })

  it('books the chosen flight and goes to the payment page', async () => {
    setToken('token')
    const calls: { path: string; method: string; body?: string }[] = []
    vi.stubGlobal(
      'fetch',
      vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
        const path = new URL(String(input)).pathname
        calls.push({ path, method: init?.method ?? 'GET', body: init?.body as string | undefined })
        if (path.endsWith('/auth/me')) {
          return Promise.resolve(
            jsonResponse({ id: 1, email: 'a@b.c', firstName: 'Ada', lastName: 'T', roles: ['ROLE_USER'] }),
          )
        }
        if (path.endsWith('/bookings')) return Promise.resolve(jsonResponse({ id: 42, expiresAt: '2027-01-05T12:30:00Z' }))
        return Promise.resolve(jsonResponse(path.endsWith('off_2') ? cheaperSlowerOffer() : offer()))
      }),
    )

    renderPage()
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: /Choose PC 991/ }))
    expect(await screen.findByText(/The fare is held until 5 Jan, \d\d:30/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Pay now' }))

    expect(await screen.findByTestId('where')).toHaveTextContent('/checkout/42')
    const post = calls.find((call) => call.method === 'POST')
    await waitFor(() => expect(post).toBeDefined())
    const body = JSON.parse(post!.body as string)
    expect(body).toMatchObject({ itemType: 'FLIGHT', externalOfferId: 'off_2', travelerCount: 1, currency: 'EUR' })
  })

  it('lets the traveller pay later: the booking stays in My bookings', async () => {
    setToken('token')
    vi.stubGlobal(
      'fetch',
      vi.fn().mockImplementation((input: RequestInfo | URL) => {
        const path = new URL(String(input)).pathname
        if (path.endsWith('/auth/me')) {
          return Promise.resolve(
            jsonResponse({ id: 1, email: 'a@b.c', firstName: 'Ada', lastName: 'T', roles: ['ROLE_USER'] }),
          )
        }
        if (path.endsWith('/bookings')) return Promise.resolve(jsonResponse({ id: 42, expiresAt: '2027-01-05T12:30:00Z' }))
        return Promise.resolve(jsonResponse(path.endsWith('off_2') ? cheaperSlowerOffer() : offer()))
      }),
    )

    renderPage()
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: /Choose PC 991/ }))
    await user.click(await screen.findByRole('button', { name: 'Pay later' }))

    expect(await screen.findByTestId('where')).toHaveTextContent('/bookings/42')
  })
})
