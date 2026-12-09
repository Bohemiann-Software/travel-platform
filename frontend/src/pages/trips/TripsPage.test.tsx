import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import { TripsPage } from './TripsPage'

function trip(overrides: Record<string, unknown> = {}) {
  return {
    id: 12,
    title: 'Portugal trip',
    destination: 'Lisbon and Porto',
    startDate: '2027-03-14',
    endDate: '2027-03-19',
    days: [],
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
    <MemoryRouter initialEntries={['/trips']}>
      <ToastProvider>
        <Routes>
          <Route path="/trips" element={<TripsPage />} />
          <Route path="/trips/:tripId" element={<p>Trip planner</p>} />
        </Routes>
      </ToastProvider>
    </MemoryRouter>,
  )
}

describe('TripsPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('lists owned trips and opens the selected planner', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse([trip()])))
    const user = userEvent.setup()

    renderPage()

    const card = within(await screen.findByRole('article', { name: 'Portugal trip' }))
    expect(card.getByText('Lisbon and Porto')).toBeInTheDocument()
    expect(card.getByText(/14 Mar 2027/)).toBeInTheDocument()
    expect(card.getByRole('link', { name: 'Open Portugal trip' })).toHaveAttribute(
      'href',
      '/trips/12',
    )

    await user.click(card.getByRole('link', { name: 'Open Portugal trip' }))
    expect(await screen.findByText('Trip planner')).toBeInTheDocument()
  })

  it('validates trip dates before creating and then refreshes the list', async () => {
    const createdTrip = trip()
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse([]))
      .mockResolvedValueOnce(jsonResponse(createdTrip, 201))
      .mockResolvedValueOnce(jsonResponse([createdTrip]))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()
    await user.click(await screen.findByRole('button', { name: 'New trip' }))
    await user.type(screen.getByRole('textbox', { name: /Trip name/ }), 'Portugal trip')
    await user.type(screen.getByRole('textbox', { name: /Destination/ }), 'Lisbon and Porto')
    await user.type(screen.getByLabelText(/Start date/), '2027-03-14')
    await user.type(screen.getByLabelText(/End date/), '2027-03-13')
    await user.click(screen.getByRole('button', { name: 'Save trip' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'End date must be on or after start date.',
    )
    expect(fetchMock).toHaveBeenCalledOnce()

    await user.clear(screen.getByLabelText(/End date/))
    await user.type(screen.getByLabelText(/End date/), '2027-03-19')
    await user.click(screen.getByRole('button', { name: 'Save trip' }))

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(3))
    expect(await screen.findByRole('article', { name: 'Portugal trip' })).toBeInTheDocument()
    const [createUrl, createOptions] = fetchMock.mock.calls[1] as [string, RequestInit]
    expect(new URL(createUrl).pathname).toBe('/api/v1/trips')
    expect(createOptions.method).toBe('POST')
    expect(JSON.parse(String(createOptions.body))).toEqual({
      title: 'Portugal trip',
      destination: 'Lisbon and Porto',
      startDate: '2027-03-14',
      endDate: '2027-03-19',
    })
  })

  it('edits an existing trip and persists the changed fields', async () => {
    const updatedTrip = trip({ title: 'Portugal by train' })
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse([trip()]))
      .mockResolvedValueOnce(jsonResponse(updatedTrip))
      .mockResolvedValueOnce(jsonResponse([updatedTrip]))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()
    const card = within(await screen.findByRole('article', { name: 'Portugal trip' }))
    await user.click(card.getByRole('button', { name: 'Edit Portugal trip' }))

    const title = screen.getByRole('textbox', { name: /Trip name/ })
    expect(title).toHaveValue('Portugal trip')
    await user.clear(title)
    await user.type(title, 'Portugal by train')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(3))
    expect(await screen.findByRole('article', { name: 'Portugal by train' })).toBeInTheDocument()
    const [url, options] = fetchMock.mock.calls[1] as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/trips/12')
    expect(options.method).toBe('PUT')
    expect(JSON.parse(String(options.body))).toMatchObject({ title: 'Portugal by train' })
  })

  it('requires delete confirmation and refreshes after the trip is deleted', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse([trip()]))
      .mockResolvedValueOnce(jsonResponse(null))
      .mockResolvedValueOnce(jsonResponse([]))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()
    const card = within(await screen.findByRole('article', { name: 'Portugal trip' }))
    await user.click(card.getByRole('button', { name: 'Delete Portugal trip' }))
    expect(screen.getByRole('dialog', { name: 'Delete trip?' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(fetchMock).toHaveBeenCalledOnce()

    await user.click(
      within(await screen.findByRole('article', { name: 'Portugal trip' })).getByRole('button', {
        name: 'Delete Portugal trip',
      }),
    )
    await user.click(screen.getByRole('button', { name: 'Delete trip' }))

    expect(await screen.findByText('No trips yet')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledTimes(3)
    expect(new URL(String(fetchMock.mock.calls[1][0])).pathname).toBe('/api/v1/trips/12')
    expect((fetchMock.mock.calls[1][1] as RequestInit).method).toBe('DELETE')
  })

  it('shows an empty state when the user has no trips', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse([])))

    renderPage()

    expect(await screen.findByText('No trips yet')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'New trip' })).toBeInTheDocument()
  })
})
