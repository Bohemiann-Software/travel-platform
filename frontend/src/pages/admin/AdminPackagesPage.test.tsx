import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import type { PackageResponse } from '../../api/packages'
import { AdminPackagesPage } from './AdminPackagesPage'

function packageItem(overrides: Partial<PackageResponse> = {}): PackageResponse {
  return {
    id: 12,
    title: 'Rome in four days',
    destination: 'Rome',
    description: 'Four days in Rome',
    durationDays: 4,
    pricePerPerson: 612,
    currency: 'USD',
    flightOrigin: 'IST',
    flightDestination: 'FCO',
    airline: 'ITA Airways',
    hotels: [{ hotelId: 7, nights: 3 }],
    activities: [{ activityId: 9, dayNumber: 2 }],
    ...overrides,
  }
}

function jsonResponse(data: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function renderPage(url = '/admin/packages') {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <ToastProvider>
        <Routes>
          <Route path="/admin/packages" element={<AdminPackagesPage />} />
        </Routes>
      </ToastProvider>
    </MemoryRouter>,
  )
}

describe('AdminPackagesPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('lists packages with available details and links to create or edit', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse([packageItem()])))

    renderPage()

    const row = within(await screen.findByRole('row', { name: /Rome in four days/ }))
    expect(screen.getByRole('heading', { name: 'Packages' })).toBeInTheDocument()
    expect(row.getByText('Rome')).toBeInTheDocument()
    expect(row.getByText('3 nights')).toBeInTheDocument()
    expect(row.getByText(/USD\s*612\.00/)).toBeInTheDocument()
    expect(row.getByRole('link', { name: 'Edit' })).toHaveAttribute(
      'href',
      '/admin/packages?edit=12',
    )
    expect(screen.getByRole('link', { name: 'New package' })).toHaveAttribute(
      'href',
      '/admin/packages?edit=new',
    )
  })

  it('opens the new-package editor without loading the hotel catalog', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse([]))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage('/admin/packages?edit=new')

    expect(await screen.findByRole('heading', { name: 'New package' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Add hotel' }))
    expect(screen.getByRole('textbox', { name: /Hotel city 1/ })).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('opens the editor for the package id in the query string', async () => {
    const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL) => {
      const path = new URL(String(input)).pathname
      if (path === '/api/v1/packages/12') return Promise.resolve(jsonResponse(packageItem()))
      if (path === '/api/v1/packages/12/component-costs') return Promise.resolve(jsonResponse(null))
      throw new Error(`Unexpected request: ${path}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    renderPage('/admin/packages?edit=12')

    expect(await screen.findByRole('textbox', { name: /Package name/ })).toHaveValue(
      'Rome in four days',
    )
    expect(screen.getByRole('heading', { name: 'Edit package' })).toBeInTheDocument()
    expect(new URL(fetchMock.mock.calls[0][0] as string).pathname).toBe('/api/v1/packages/12')
    expect(fetchMock.mock.calls.map(([input]) => new URL(String(input)).pathname))
      .toContain('/api/v1/packages/12/component-costs')
  })

  it('sends the admin search filters to the packages API', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse([packageItem()]))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()
    await screen.findByRole('row', { name: /Rome in four days/ })

    await user.type(screen.getByRole('textbox', { name: 'Destination' }), 'Rome')
    await user.type(screen.getByRole('textbox', { name: 'Search packages' }), 'four days')
    await user.click(screen.getByRole('button', { name: 'Search' }))

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2))
    const url = new URL(fetchMock.mock.calls[1][0] as string)
    expect(url.searchParams.get('destination')).toBe('Rome')
    expect(url.searchParams.get('keyword')).toBe('four days')
  })

  it('does not deactivate a package when the admin cancels the confirmation', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse([packageItem()]))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Deactivate Rome in four days' }))

    expect(screen.getByRole('dialog', { name: 'Deactivate package?' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('deactivates only after confirmation and refreshes the list', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse([packageItem()]))
      .mockResolvedValueOnce(jsonResponse(null))
      .mockResolvedValueOnce(jsonResponse([]))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Deactivate Rome in four days' }))
    await user.click(screen.getByRole('button', { name: 'Deactivate package' }))

    expect(await screen.findByText('No active packages')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledTimes(3)
    expect(new URL(fetchMock.mock.calls[1][0] as string).pathname).toBe('/api/v1/packages/12')
    expect((fetchMock.mock.calls[1][1] as RequestInit).method).toBe('DELETE')
  })

  it('shows a backend error when package deactivation fails', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse([packageItem()]))
      .mockResolvedValueOnce(jsonResponse(null, 500, 'Package could not be deactivated'))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Deactivate Rome in four days' }))
    await user.click(screen.getByRole('button', { name: 'Deactivate package' }))

    expect(await screen.findByText('Package could not be deactivated')).toBeInTheDocument()
    expect(screen.getByRole('dialog', { name: 'Deactivate package?' })).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })
})
