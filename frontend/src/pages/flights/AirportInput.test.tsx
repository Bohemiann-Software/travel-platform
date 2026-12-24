import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { beforeEach, expect, it, vi } from 'vitest'
import { searchAirports } from '../../api/flights'
import { AirportInput } from './AirportInput'

vi.mock('../../api/flights', () => ({ searchAirports: vi.fn() }))

function Field() {
  const [code, setCode] = useState('')
  return (
    <>
      <label htmlFor="from">From</label>
      <AirportInput id="from" value={code} onChange={setCode} />
      <output>{code}</output>
    </>
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(searchAirports).mockResolvedValue([
    { code: 'KYA', name: 'Konya Airport', city: 'Konya', countryCode: 'TR' },
  ] as never)
})

it('takes a city name and turns it into the airport code on leaving the field', async () => {
  const user = userEvent.setup()
  render(<Field />)
  await user.type(screen.getByLabelText('From'), 'Konya')
  await waitFor(() => expect(searchAirports).toHaveBeenLastCalledWith('Konya'))
  await user.tab()
  expect(screen.getByRole('status')).toHaveTextContent('KYA')
})

it('still takes a three letter code typed by hand, in capitals', async () => {
  const user = userEvent.setup()
  render(<Field />)
  await user.type(screen.getByLabelText('From'), 'saw')
  await user.tab()
  expect(screen.getByRole('status')).toHaveTextContent('SAW')
})

it('shows its own list of suggestions and takes the one clicked', async () => {
  const user = userEvent.setup()
  render(<Field />)
  await user.type(screen.getByLabelText('From'), 'kon')
  await user.click(await screen.findByRole('option', { name: /KYA.*Konya/ }))
  expect(screen.getByRole('status')).toHaveTextContent('KYA')
  expect(screen.getByLabelText('From')).toHaveValue('KYA')
  expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
})

it('picks a suggestion with the arrow keys and Enter', async () => {
  const user = userEvent.setup()
  render(<Field />)
  await user.type(screen.getByLabelText('From'), 'kon')
  await screen.findByRole('option', { name: /KYA/ })
  await user.keyboard('{ArrowDown}{Enter}')
  expect(screen.getByRole('status')).toHaveTextContent('KYA')
})
