import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import type { PackageResponse } from '../../api/packages'
import { AdminPackageForm } from './AdminPackageForm'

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
    flights: [{ origin: 'IST', destination: 'FCO', airline: 'ITA Airways' }],
    departures: [{ departureDate: '2030-01-15', capacity: 20 }],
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

function renderForm(packageId: number | null = null) {
  const onCancel = vi.fn()
  const onSaved = vi.fn()
  render(
    <ToastProvider>
      <AdminPackageForm packageId={packageId} onCancel={onCancel} onSaved={onSaved} />
    </ToastProvider>,
  )
  return { onCancel, onSaved }
}

describe('AdminPackageForm', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('creates a package with multiple flights, hotels and activities', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(packageItem(), 201))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm()

    await user.type(screen.getByRole('textbox', { name: /Package name/ }), 'Rome in four days')
    await user.type(screen.getByRole('textbox', { name: /Destination/ }), 'Rome')
    await user.type(screen.getByRole('spinbutton', { name: /Duration \(days\)/ }), '4')
    await user.type(screen.getByRole('spinbutton', { name: /Price per person \(EUR\)/ }), '612')
    await user.type(screen.getByRole('textbox', { name: 'Description' }), 'Four days in Rome')
    await user.click(screen.getByRole('button', { name: 'Add flight' }))
    await user.type(screen.getByRole('textbox', { name: 'Origin 1' }), 'IST')
    await user.type(screen.getByRole('textbox', { name: 'Destination 1' }), 'FCO')
    await user.type(screen.getByRole('textbox', { name: 'Airline 1' }), 'ITA Airways')
    await user.click(screen.getByRole('button', { name: 'Add flight' }))
    await user.type(screen.getByRole('spinbutton', { name: 'Flight ID 2 (optional)' }), '42')
    await user.type(screen.getByRole('textbox', { name: 'Origin 2' }), 'FCO')
    await user.type(screen.getByRole('textbox', { name: 'Destination 2' }), 'IST')
    await user.click(screen.getByRole('button', { name: 'Add departure' }))
    fireEvent.change(screen.getByLabelText(/Departure date 1/), {
      target: { value: '2030-01-15' },
    })
    await user.type(screen.getByRole('spinbutton', { name: /Maximum travelers 1/ }), '20')

    await user.click(screen.getByRole('button', { name: 'Add hotel' }))
    await user.type(screen.getByRole('spinbutton', { name: /Hotel ID 1/ }), '7')
    await user.type(screen.getByRole('spinbutton', { name: /Nights 1/ }), '3')
    await user.click(screen.getByRole('button', { name: 'Add hotel' }))
    await user.type(screen.getByRole('spinbutton', { name: /Hotel ID 2/ }), '8')
    await user.type(screen.getByRole('spinbutton', { name: /Nights 2/ }), '1')
    await user.click(screen.getByRole('button', { name: 'Add activity' }))
    await user.type(screen.getByRole('spinbutton', { name: /Activity ID 1/ }), '9')
    await user.type(screen.getByRole('spinbutton', { name: /Day number 1/ }), '2')
    await user.click(screen.getByRole('button', { name: 'Add activity' }))
    await user.type(screen.getByRole('spinbutton', { name: /Activity ID 2/ }), '10')
    await user.type(screen.getByRole('spinbutton', { name: /Day number 2/ }), '3')

    await user.click(screen.getByRole('button', { name: 'Save package' }))

    await waitFor(() => expect(onSaved).toHaveBeenCalledOnce())
    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/packages')
    expect(options.method).toBe('POST')
    expect(JSON.parse(String(options.body))).toEqual({
      title: 'Rome in four days',
      destination: 'Rome',
      description: 'Four days in Rome',
      durationDays: 4,
      pricePerPerson: 612,
      currency: 'EUR',
      flightOrigin: 'IST',
      flightDestination: 'FCO',
      airline: 'ITA Airways',
      flights: [
        { flightId: null, origin: 'IST', destination: 'FCO', airline: 'ITA Airways' },
        { flightId: 42, origin: 'FCO', destination: 'IST', airline: null },
      ],
      departures: [{ departureDate: '2030-01-15', capacity: 20 }],
      hotels: [
        { hotelId: 7, nights: 3 },
        { hotelId: 8, nights: 1 },
      ],
      activities: [
        { activityId: 9, dayNumber: 2 },
        { activityId: 10, dayNumber: 3 },
      ],
    })
  })

  it('loads and updates an existing package using its id and currency', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse(packageItem()))
      .mockResolvedValueOnce(jsonResponse(packageItem({ title: 'Rome revised' })))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm(12)

    const title = await screen.findByRole('textbox', { name: /Package name/ })
    expect(title).toHaveValue('Rome in four days')
    expect(screen.getByRole('spinbutton', { name: /Price per person \(USD\)/ })).toHaveValue(612)
    expect(screen.getByLabelText(/Departure date 1/)).toHaveValue('2030-01-15')
    expect(screen.getByRole('spinbutton', { name: /Maximum travelers 1/ })).toHaveValue(20)

    await user.clear(title)
    await user.type(title, 'Rome revised')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    await waitFor(() => expect(onSaved).toHaveBeenCalledOnce())
    expect(new URL(fetchMock.mock.calls[0][0] as string).pathname).toBe('/api/v1/packages/12')
    const [url, options] = fetchMock.mock.calls[1] as [string, RequestInit]
    expect(new URL(url).pathname).toBe('/api/v1/packages/12')
    expect(options.method).toBe('PUT')
    expect(JSON.parse(String(options.body))).toMatchObject({
      title: 'Rome revised',
      currency: 'USD',
      flights: [{ flightId: null, origin: 'IST', destination: 'FCO', airline: 'ITA Airways' }],
      departures: [{ departureDate: '2030-01-15', capacity: 20 }],
      hotels: [{ hotelId: 7, nights: 3 }],
      activities: [{ activityId: 9, dayNumber: 2 }],
    })
  })

  it('does not send a request when required package fields are empty', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm()

    await user.click(screen.getByRole('button', { name: 'Save package' }))

    expect(fetchMock).not.toHaveBeenCalled()
    expect(onSaved).not.toHaveBeenCalled()
  })

  it('shows backend save errors without closing the form', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(jsonResponse(null, 400, 'Package title is already in use'))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    const { onSaved } = renderForm()

    await user.type(screen.getByRole('textbox', { name: /Package name/ }), 'Rome in four days')
    await user.type(screen.getByRole('textbox', { name: /Destination/ }), 'Rome')
    await user.type(screen.getByRole('spinbutton', { name: /Duration \(days\)/ }), '4')
    await user.type(screen.getByRole('spinbutton', { name: /Price per person \(EUR\)/ }), '612')
    await user.click(screen.getByRole('button', { name: 'Add departure' }))
    fireEvent.change(screen.getByLabelText(/Departure date 1/), {
      target: { value: '2030-01-15' },
    })
    await user.type(screen.getByRole('spinbutton', { name: /Maximum travelers 1/ }), '20')
    await user.click(screen.getByRole('button', { name: 'Save package' }))

    expect(await screen.findByText('Package title is already in use')).toBeInTheDocument()
    expect(onSaved).not.toHaveBeenCalled()
  })
})
