import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { PackageListPage } from './PackageListPage'
import type { PackageResponse } from '../../api/packages'

function packageItem(overrides: Partial<PackageResponse> = {}): PackageResponse {
  return {
    id: 12,
    title: 'Rome in four days',
    destination: 'Rome',
    description: 'Four days in Rome',
    durationDays: 4,
    pricePerPerson: 612,
    currency: 'USD',
    ourRating: { average: 4.5, count: 2 },
    flightOrigin: 'IST',
    flightDestination: 'FCO',
    airline: 'ITA Airways',
    flights: [
      { origin: 'IST', destination: 'FCO', airline: 'ITA Airways', displayOrder: 2 },
      { flightId: 42, origin: 'FCO', destination: 'IST', displayOrder: 3 },
    ],
    hotels: [{ hotelId: 7, nights: 3, displayOrder: 0 }],
    activities: [{ activityId: 9, dayNumber: 2, displayOrder: 1 }],
    ...overrides,
  }
}

function jsonResponse(data: unknown, status = 200): Response {
  return new Response(JSON.stringify({ success: status < 400, message: 'Success', data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/packages']}>
      <Routes>
        <Route path="/packages" element={<PackageListPage />} />
        <Route path="/packages/:packageId" element={<p>package detail route</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('PackageListPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('shows package details, our rating, and the package currency', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse([packageItem()])))

    renderPage()

    const row = within(await screen.findByRole('row', { name: /Rome in four days/ }))
    expect(screen.getByRole('heading', { name: 'Travel packages' })).toBeInTheDocument()
    expect(row.getByRole('link', { name: 'Rome in four days' })).toHaveAttribute(
      'href',
      '/packages/12',
    )
    expect(row.getByText('Rome')).toBeInTheDocument()
    expect(row.getByRole('cell', { name: /Hotel #7/ }).textContent).toBe(
      'Hotel #7 · Day 2 · Activity #9 · Flight IST → FCO · ITA Airways · Flight FCO → IST · ID 42',
    )
    expect(row.getByText(/IST → FCO/)).toBeInTheDocument()
    expect(row.getByText(/FCO → IST · ID 42/)).toBeInTheDocument()
    expect(row.getByText('3 nights')).toBeInTheDocument()
    expect(row.getByText('4.5 / 5')).toBeInTheDocument()
    expect(row.getByText('our reviews (2)')).toBeInTheDocument()
    expect(row.getByText(/USD\s*612\.00/)).toBeInTheDocument()
  })

  it('sends the destination and keyword search to the packages API', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse([packageItem()]))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()
    await screen.findByRole('row', { name: /Rome in four days/ })

    await user.type(screen.getByRole('textbox', { name: 'Destination' }), 'Rome')
    await user.type(screen.getByRole('textbox', { name: 'Search packages' }), 'four days')
    await user.click(screen.getByRole('button', { name: 'Show packages' }))

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2))
    const url = new URL(fetchMock.mock.calls[1][0] as string)
    expect(url.pathname).toMatch(/\/packages$/)
    expect(url.searchParams.get('destination')).toBe('Rome')
    expect(url.searchParams.get('keyword')).toBe('four days')
  })

  it('shows an empty state when no packages match', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse([])))

    renderPage()

    expect(await screen.findByText('No packages match this search')).toBeInTheDocument()
  })

  it('offers a retry when loading packages fails', async () => {
    const fetchMock = vi
      .fn()
      .mockRejectedValueOnce(new TypeError('Failed to fetch'))
      .mockResolvedValueOnce(jsonResponse([packageItem()]))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()

    await screen.findByText(/could not be reached/i)
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('row', { name: /Rome in four days/ })).toBeInTheDocument()
  })
})
