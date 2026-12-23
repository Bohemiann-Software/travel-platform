import { useState } from 'react'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, it, vi } from 'vitest'
import {
  StartingCapacitiesEditor, StartingFlightEditor, StartingPointsFields, type StartingOptionDraft,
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
  await user.type(within(flights).getByLabelText(/Arrival airport 1/), 'IST')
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
