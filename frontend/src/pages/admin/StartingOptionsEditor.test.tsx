import { useState } from 'react'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, it, vi } from 'vitest'
import { StartingOptionsEditor, type StartingOptionDraft } from './StartingOptionsEditor'

function Editor() {
  const [options, setOptions] = useState<StartingOptionDraft[]>([])
  return <StartingOptionsEditor options={options} dates={['2030-01-15']} currency="EUR" onChange={setOptions} />
}

afterEach(() => {
  vi.unstubAllGlobals()
})

it('allows an admin to select a searched flight for a starting airport and date', async () => {
  const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL) => {
    const url = new URL(String(input))
    const data = url.pathname.endsWith('/airports') ? [] : {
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
  await user.selectOptions(screen.getByLabelText(/Departure date/), '2030-01-15')
  await user.type(screen.getByLabelText(/Starting airport/), 'JFK')
  await user.type(screen.getByLabelText(/Arrival airport/), 'IST')
  await user.type(screen.getByLabelText(/Package price per person/), '900')
  await user.type(screen.getByLabelText(/Maximum travellers/), '4')
  await user.click(screen.getByRole('button', { name: 'Search starting flights' }))
  await user.click(await screen.findByRole('button', { name: 'Select starting flight' }))
  expect(screen.getByText(/Selected: JFK → IST · US1 · 2030-01-15/)).toBeInTheDocument()
  const request = fetchMock.mock.calls.find(([input]) => new URL(String(input)).pathname.endsWith('/flights/search'))
  const query = new URL(String(request?.[0])).searchParams
  expect(query.get('origin')).toBe('JFK')
  expect(query.get('departureDate')).toBe('2030-01-15')

  await user.clear(screen.getByLabelText(/Starting airport/))
  expect(screen.queryByText(/Selected: JFK/)).not.toBeInTheDocument()
})
