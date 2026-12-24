import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, expect, it, vi } from 'vitest'
import { CityInput } from './CityInput'

function Field() {
  const [city, setCity] = useState('')
  const [country, setCountry] = useState('')
  return (
    <>
      <label htmlFor="city">City</label>
      <CityInput
        id="city"
        value={city}
        onType={setCity}
        onPick={(name, code) => {
          setCity(name)
          setCountry(code)
        }}
      />
      <output>{country}</output>
    </>
  )
}

const places = {
  results: [
    { name: 'Artvin', country: 'Türkiye', country_code: 'TR', admin1: 'Artvin', feature_code: 'PPLA' },
    { name: 'Artville', country: 'United States', country_code: 'US', admin1: 'Kentucky', feature_code: 'PPL' },
    { name: 'Artvin Dam', country: 'Türkiye', country_code: 'TR', feature_code: 'DAM' },
  ],
}

afterEach(() => vi.unstubAllGlobals())

it('lists the towns that match and takes the country of the one picked', async () => {
  vi.stubGlobal('fetch', vi.fn().mockImplementation(() => Promise.resolve(new Response(JSON.stringify(places)))))
  const user = userEvent.setup()
  render(<Field />)

  await user.type(screen.getByLabelText('City'), 'Artv')
  expect(await screen.findByRole('option', { name: /Artville.*United States/ })).toBeInTheDocument()
  expect(screen.queryByRole('option', { name: /Dam/ })).not.toBeInTheDocument()
  await user.click(screen.getByRole('option', { name: /Artvin.*Türkiye/ }))

  expect(screen.getByLabelText('City')).toHaveValue('Artvin')
  expect(screen.getByRole('status')).toHaveTextContent('TR')
  expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
})

it('stays a plain box when the place service cannot be reached', async () => {
  vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')))
  const user = userEvent.setup()
  render(<Field />)

  await user.type(screen.getByLabelText('City'), 'Rize')

  expect(screen.getByLabelText('City')).toHaveValue('Rize')
  expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
})
