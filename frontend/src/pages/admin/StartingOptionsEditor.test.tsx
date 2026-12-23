import { useState } from 'react'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, it, vi } from 'vitest'
import {
  StartingCapacitiesEditor, StartingFlightEditor, StartingPointsFields, StartingReturnFlightEditor, type StartingOptionDraft,
} from './StartingOptionsEditor'

function Editor() {
  const [options, setOptions] = useState<StartingOptionDraft[]>([])
  return <>
    <StartingPointsFields options={options} dates={['2030-01-15', '2030-01-20']} onChange={setOptions} />
    <section aria-label="Flight editor">
      {options.map((option, index) => (
        <StartingFlightEditor key={`${option.id}-${option.origin}-${option.departureDate}`} option={option} index={index}
          onChange={(next) => setOptions((current) => current.map((item) => item.id === option.id ? next : item))} />
      ))}
    </section>
    <StartingCapacitiesEditor options={options} dates={['2030-01-15', '2030-01-20']} currency="EUR" onChange={setOptions} />
  </>
}

afterEach(() => vi.unstubAllGlobals())

it('uses the selected country and airport as the flight origin and sets capacity below', async () => {
  const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL) => {
    const url = new URL(String(input))
    const data = url.pathname.endsWith('/airports') ? [
      { code: 'JFK', name: 'John F. Kennedy Airport', city: 'New York', countryCode: 'US', timeZone: 'America/New_York' },
      { code: 'SVO', name: 'Sheremetyevo', city: 'Moscow', countryCode: 'RU', timeZone: 'Europe/Moscow' },
    ] : {
      fallbackData: false, dataSource: 'duffel', content: [{
        source: 'duffel', offerId: 'us-offer', airlineName: 'Airline', pricePerPassenger: 500, currency: 'EUR',
        slices: [{ originCode: 'JFK', destinationCode: 'IST', departingAtLocal: '2030-01-15T08:00:00',
          arrivingAtLocal: '2030-01-15T19:00:00', durationMinutes: 660, stops: 0,
          segments: [{ carrierCode: 'US', flightNumber: '1' }] }],
      }],
    }
    return Promise.resolve(new Response(JSON.stringify({ success: true, data }), {
      headers: { 'Content-Type': 'application/json' },
    }))
  })

  vi.stubGlobal('fetch', fetchMock)
  const user = userEvent.setup()
  render(<Editor />)

  await user.click(screen.getByRole('button', { name: 'Add starting point' }))
  await user.selectOptions(screen.getByLabelText(/Starting country 1/), 'US')
  await screen.findByRole('option', { name: /New York.*JFK/ })
  expect(screen.queryByRole('option', { name: /Moscow.*SVO/ })).not.toBeInTheDocument()
  await user.selectOptions(screen.getByLabelText(/Starting airport 1/), 'JFK')
  await user.selectOptions(screen.getByLabelText(/Starting departure date 1/), '2030-01-15')
  await user.type(screen.getByLabelText(/Single adult total 1/), '900')
  await user.type(screen.getByLabelText(/Two adults total 1/), '1500')
  await user.type(screen.getByLabelText(/Maximum travelers 1/), '4')

  const flights = screen.getByRole('region', { name: 'Flight editor' })
  expect(within(flights).getByText(/From: United States · JFK/)).toBeInTheDocument()
  expect(within(flights).queryByLabelText(/Starting airport/)).not.toBeInTheDocument()
  const arrival = within(flights).getByLabelText(/Arrival airport 1/)
  await user.type(arrival, 'JFK')
  await user.click(within(flights).getByRole('button', { name: 'Search starting flights' }))
  expect(within(flights).getByRole('alert')).toHaveTextContent('The starting and arrival airports must be different.')
  expect(fetchMock.mock.calls.some(([input]) => new URL(String(input)).pathname.endsWith('/flights/search'))).toBe(false)
  await user.clear(arrival)
  await user.type(arrival, 'IST')
  await user.click(within(flights).getByRole('button', { name: 'Search starting flights' }))
  const results = await within(flights).findByRole('list', { name: 'Starting flight results 1' })
  expect(results).toHaveTextContent('JFK → IST')
  expect(results).toHaveTextContent('500 EUR per person')
  const select = within(results).getByRole('button', { name: 'Select starting flight' })
  expect(select).toHaveClass('btn--secondary')
  await user.click(select)
  expect(within(flights).getByText(/Selected: JFK → IST · US1/)).toBeInTheDocument()
  await user.click(within(flights).getByRole('button', { name: 'Remove selected flight' }))
  expect(within(flights).queryByText(/Selected: JFK/)).not.toBeInTheDocument()
  expect(within(flights).getByLabelText(/Arrival airport 1/)).toHaveValue('IST')
  expect(screen.getByLabelText(/Maximum travelers 1/)).toHaveValue(4)
  await user.click(select)
  expect(within(flights).getByText(/Selected: JFK → IST · US1/)).toBeInTheDocument()
  const request = fetchMock.mock.calls.find(([input]) => new URL(String(input)).pathname.endsWith('/flights/search'))
  const query = new URL(String(request?.[0])).searchParams
  expect(query.get('origin')).toBe('JFK')
  expect(query.get('departureDate')).toBe('2030-01-15')

  await user.click(screen.getByRole('button', { name: 'Add date for starting point 1' }))
  await user.selectOptions(screen.getByLabelText(/Starting departure date 2/), '2030-01-20')
  await user.type(screen.getByLabelText(/Maximum travelers 2/), '2')
  expect(within(flights).getAllByText(/From: United States · JFK/)).toHaveLength(2)
  expect(within(flights).getByText(/Selected: JFK → IST · US1/)).toBeInTheDocument()
  expect(screen.getByLabelText(/Maximum travelers 1/)).toHaveValue(4)
  expect(screen.getByLabelText(/Maximum travelers 2/)).toHaveValue(2)

  await user.selectOptions(screen.getByLabelText(/Starting departure date 1/), '2030-01-20')
  expect(within(flights).queryByText(/Selected: JFK/)).not.toBeInTheDocument()
})

it('explains why a return flight cannot depart from the starting airport and searches a valid route', async () => {
  const option: StartingOptionDraft = {
    id: 'one', pointId: 'point', countryCode: 'IS', origin: 'KEF', departureDate: '2030-01-15',
    capacity: '4', price: '900', doublePrice: '1500', flight: null,
  }
  const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL) => {
    const url = new URL(String(input))
    const data = url.pathname.endsWith('/airports') ? [] : {
      fallbackData: false, dataSource: 'duffel', content: [{
        source: 'duffel', offerId: 'return', airlineName: 'Airline', pricePerPassenger: 200, currency: 'EUR',
        slices: [{ originCode: 'IST', destinationCode: 'KEF', departingAtLocal: '2030-01-18T08:00:00',
          arrivingAtLocal: '2030-01-18T13:00:00', durationMinutes: 300, stops: 0,
          segments: [{ carrierCode: 'TK', flightNumber: '1' }] }],
      }],
    }
    return Promise.resolve(new Response(JSON.stringify({ success: true, data }), {
      headers: { 'Content-Type': 'application/json' },
    }))
  })
  vi.stubGlobal('fetch', fetchMock)
  const onChange = vi.fn()
  const user = userEvent.setup()
  render(<StartingReturnFlightEditor option={option} index={1} returnDate="2030-01-18" onChange={onChange} />)

  const airport = screen.getByLabelText(/Return departure airport 2/)
  await user.type(airport, 'KEF')
  await user.click(screen.getByRole('button', { name: 'Search return flights' }))
  expect(screen.getByRole('alert')).toHaveTextContent('Return departure airport must differ from the starting airport (KEF)')
  expect(fetchMock.mock.calls.some(([input]) => new URL(String(input)).pathname.endsWith('/flights/search'))).toBe(false)

  await user.clear(airport)
  await user.type(airport, 'IST')
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Search return flights' }))
  const results = await screen.findByRole('list', { name: 'Return flight results 2' })
  expect(results).toHaveTextContent('IST → KEF')
  await user.click(within(results).getByRole('button', { name: 'Select return flight' }))
  expect(onChange).toHaveBeenLastCalledWith(expect.objectContaining({
    returnFlight: expect.objectContaining({ origin: 'IST', destination: 'KEF' }),
  }))
  const request = fetchMock.mock.calls.find(([input]) => new URL(String(input)).pathname.endsWith('/flights/search'))
  const query = new URL(String(request?.[0])).searchParams
  expect(query.get('origin')).toBe('IST')
  expect(query.get('destination')).toBe('KEF')
})

it('shows specific validation details returned by the flight search API', async () => {
  const option: StartingOptionDraft = {
    id: 'one', pointId: 'point', countryCode: 'IS', origin: 'KEF', departureDate: '2030-01-15',
    capacity: '4', price: '900', doublePrice: '1500', flight: null,
  }
  vi.stubGlobal('fetch', vi.fn().mockImplementation((input: RequestInfo | URL) => {
    const airportSearch = new URL(String(input)).pathname.endsWith('/airports')
    return Promise.resolve(new Response(JSON.stringify(airportSearch
      ? { success: true, data: [] }
      : { success: false, message: 'Validation failed for one or more fields',
          data: { departureDate: 'Departure date cannot be in the past' } }), {
      status: airportSearch ? 200 : 400, headers: { 'Content-Type': 'application/json' },
    }))
  }))
  const user = userEvent.setup()
  render(<StartingReturnFlightEditor option={option} index={0} returnDate="2030-01-18" onChange={vi.fn()} />)
  await user.type(screen.getByLabelText(/Return departure airport 1/), 'IST')
  await user.click(screen.getByRole('button', { name: 'Search return flights' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Departure date cannot be in the past')
})
