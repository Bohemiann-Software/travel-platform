import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { addDays, localToday } from '../../lib/dates'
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

    const row = within(await screen.findByRole('listitem'))
    expect(screen.getByRole('heading', { name: 'Travel packages' })).toBeInTheDocument()
    expect(row.getByRole('link', { name: 'Rome in four days' })).toHaveAttribute('href', '/packages/12')
    expect(row.getByText('Rome · Italy')).toBeInTheDocument()
    expect(row.getByText(/Hotel #7 · Day 2 · Activity #9 · Flight IST → FCO/)).toBeInTheDocument()
    expect(row.getByText('3 nights')).toBeInTheDocument()
    expect(row.getByText('4.5 / 5')).toBeInTheDocument()
    expect(row.getByText('our reviews (2)')).toBeInTheDocument()
    expect(row.getByText(/USD\s*612\.00/)).toBeInTheDocument()
  })

  it('shows the package cover instead of the destination fallback', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse([
      packageItem({ destination: 'Unknown city', coverImageUrl: 'https://example.com/cover.jpg' }),
    ])))
    renderPage()
    const row = within(await screen.findByRole('listitem'))
    expect(row.getByRole('presentation')).toHaveAttribute('src', 'https://example.com/cover.jpg')
    expect(row.queryByText('UNK')).not.toBeInTheDocument()
  })

  it('finds a city from the first letters and shows its country', async () => {
    const user = userEvent.setup()
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          jsonResponse([
            packageItem({ id: 1, title: 'Bosphorus trip', destination: 'Istanbul' }),
            packageItem({ id: 2, title: 'Pyramids trip', destination: 'Cairo' }),
            packageItem({ id: 3, title: 'Cappadocia trip', destination: 'Cappadocia' }),
          ]),
        ),
      ),
    )
    renderPage()
    await screen.findByText('Bosphorus trip')

    await user.type(screen.getByLabelText('City'), 'ist')
    await user.click(await screen.findByRole('option', { name: 'Istanbul' }))
    // choosing the city fills in its country
    expect(screen.getByRole('combobox', { name: 'Country' })).toHaveValue('Türkiye')
    expect(screen.queryByText('Pyramids trip')).not.toBeInTheDocument()

    // a country alone means every city in it
    await user.clear(screen.getByLabelText('City'))
    expect(screen.getByText('Bosphorus trip')).toBeInTheDocument()
    expect(screen.getByText('Cappadocia trip')).toBeInTheDocument()
    expect(screen.queryByText('Pyramids trip')).not.toBeInTheDocument()

    // empty boxes mean anywhere
    await user.clear(screen.getByRole('combobox', { name: 'Country' }))
    expect(screen.getByText('Pyramids trip')).toBeInTheDocument()
  })

  it('sorts the packages by price when asked', async () => {
    const user = userEvent.setup()
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          jsonResponse([
            packageItem({ id: 1, title: 'Dear trip', pricePerPerson: 900 }),
            packageItem({ id: 2, title: 'Cheap trip', pricePerPerson: 300 }),
          ]),
        ),
      ),
    )
    renderPage()
    await screen.findByText('Dear trip')
    const titles = () => screen.getAllByRole('link').map((link) => link.textContent).filter((text) => /trip$/.test(text ?? ''))
    expect(titles()).toEqual(['Dear trip', 'Cheap trip'])
    await user.selectOptions(screen.getByLabelText('Sort by'), 'price-asc')
    expect(titles()).toEqual(['Cheap trip', 'Dear trip'])
  })

  it('filters the packages by the highest price', async () => {
    const user = userEvent.setup()
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          jsonResponse([
            packageItem({ id: 1, title: 'Dear trip', pricePerPerson: 900 }),
            packageItem({ id: 2, title: 'Cheap trip', pricePerPerson: 300 }),
          ]),
        ),
      ),
    )
    renderPage()
    await screen.findByText('Dear trip')
    await user.type(screen.getByLabelText('Max price (EUR)'), '500')
    expect(screen.queryByText('Dear trip')).not.toBeInTheDocument()
    expect(screen.getByText('Cheap trip')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Clear all' }))
    expect(screen.getByText('Dear trip')).toBeInTheDocument()
  })

  it('shows an empty state when no packages match', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse([])))

    renderPage()

    expect(await screen.findByText('No packages match this search')).toBeInTheDocument()
  })

  it('filters by the country the package starts in and keeps the choice for other pages', async () => {
    const user = userEvent.setup()
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          jsonResponse([
            packageItem({ id: 1, title: 'From Istanbul trip', originCountryCode: 'TR' }),
            packageItem({ id: 2, title: 'From Paris trip', originCountryCode: 'FR' }),
          ]),
        ),
      ),
    )
    renderPage()
    await screen.findByText('From Istanbul trip')
    await user.selectOptions(screen.getByLabelText('Starting from'), 'FR')
    expect(screen.queryByText('From Istanbul trip')).not.toBeInTheDocument()
    expect(screen.getByText('From Paris trip')).toBeInTheDocument()
    expect(window.localStorage.getItem('travel-platform.origin-country')).toBe('FR')
  })

  it('opens with the start country chosen on the home page', async () => {
    window.localStorage.setItem('travel-platform.origin-country', 'TR')
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          jsonResponse([
            packageItem({ id: 1, title: 'From Istanbul trip', originCountryCode: 'TR' }),
            packageItem({ id: 2, title: 'From Paris trip', originCountryCode: 'FR' }),
          ]),
        ),
      ),
    )
    renderPage()
    expect(await screen.findByText('From Istanbul trip')).toBeInTheDocument()
    expect(screen.queryByText('From Paris trip')).not.toBeInTheDocument()
  })

  it('finds a package by any starting option and uses the matching country’s price', async () => {
    window.localStorage.setItem('travel-platform.origin-country', 'US')
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse([
      packageItem({ title: 'Two starting points', originCountryCode: 'TR', startingOptions: [
        { key: 'tr', countryCode: 'TR', departureDate: '2030-01-15', capacity: 4, pricePerPerson: 300,
          flight: { origin: 'IST', destination: 'FCO' } },
        { key: 'us', countryCode: 'US', departureDate: '2030-01-15', capacity: 2, pricePerPerson: 900,
          flight: { origin: 'JFK', destination: 'FCO' } },
      ], departures: [{ departureDate: '2030-01-15', capacity: 6 }] }),
    ])))
    const user = userEvent.setup()
    renderPage()
    const row = within(await screen.findByRole('listitem'))
    expect(row.getByText('Two starting points')).toBeInTheDocument()
    expect(row.getByText(/USD\s*900\.00/)).toBeInTheDocument()
    await user.type(screen.getByLabelText('Max price (EUR)'), '500')
    expect(screen.queryByText('Two starting points')).not.toBeInTheDocument()
  })

  it('does not show other packages when the saved start country has no matching packages', async () => {
    window.localStorage.setItem('travel-platform.origin-country', 'DE')
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse([
        packageItem({ id: 1, title: 'From Istanbul trip', originCountryCode: 'TR', pricePerPerson: 300 }),
        packageItem({ id: 2, title: 'From Paris trip', originCountryCode: 'FR', pricePerPerson: 900 }),
      ])),
    )
    const user = userEvent.setup()
    renderPage()

    expect(await screen.findByText(/No packages starting from Germany match these filters/)).toBeInTheDocument()
    expect(screen.queryByText('From Istanbul trip')).not.toBeInTheDocument()
    expect(screen.queryByText('From Paris trip')).not.toBeInTheDocument()

    await user.type(screen.getByLabelText('Max price (EUR)'), '500')
    expect(screen.queryByText('From Istanbul trip')).not.toBeInTheDocument()
    expect(screen.queryByText('From Paris trip')).not.toBeInTheDocument()
    expect(screen.getByLabelText('Starting from')).toHaveValue('DE')
  })

  it('does not show a country fallback message when other filters exclude every package', async () => {
    window.localStorage.setItem('travel-platform.origin-country', 'DE')
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse([packageItem({ originCountryCode: 'TR' })])))
    const user = userEvent.setup()
    renderPage()

    await screen.findByText(/No packages starting from Germany match these filters/)
    await user.type(screen.getByLabelText('Max price (EUR)'), '1')
    expect(screen.getByText('No packages match this search')).toBeInTheDocument()
    expect(screen.queryByText(/Showing packages from other locations/)).not.toBeInTheDocument()
  })

  it('scopes country chips and destination suggestions to the chosen start country', async () => {
    const user = userEvent.setup()
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        jsonResponse([
          packageItem({ id: 1, title: 'Paris getaway', destination: 'Paris', originCountryCode: 'TR' }),
          packageItem({ id: 2, title: 'Lisbon getaway', destination: 'Lisbon', originCountryCode: 'GB' }),
        ]),
      ),
    )
    renderPage()
    await screen.findByText('Paris getaway')

    const chips = screen.getByRole('group', { name: 'Countries' })
    expect(within(chips).getByRole('button', { name: 'France' })).toBeInTheDocument()
    expect(within(chips).getByRole('button', { name: 'Portugal' })).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Starting from'), 'TR')
    expect(within(chips).getByRole('button', { name: 'France' })).toBeInTheDocument()
    expect(within(chips).queryByRole('button', { name: 'Portugal' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('combobox', { name: 'Country' }))
    const countryList = screen.getByRole('listbox')
    expect(within(countryList).getByRole('option', { name: 'France' })).toBeInTheDocument()
    expect(within(countryList).queryByRole('option', { name: 'Portugal' })).not.toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Starting from'), 'DE')
    expect(within(chips).getByRole('button', { name: 'All' })).toBeInTheDocument()
    expect(within(chips).queryByRole('button', { name: 'France' })).not.toBeInTheDocument()
    expect(within(chips).queryByRole('button', { name: 'Portugal' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('combobox', { name: 'Country' }))
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
  })

  it('recognises Denver, Moscow, and Cape Town in country chips and country filtering', async () => {
    const user = userEvent.setup()
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        jsonResponse([
          packageItem({ id: 1, title: 'Bohemia Week', destination: 'Denver' }),
          packageItem({ id: 2, title: 'Escape', destination: 'Moscow' }),
          packageItem({ id: 3, title: 'New Start', destination: 'Cape Town' }),
          packageItem({ id: 4, title: 'Aloha', destination: 'Paris' }),
          packageItem({ id: 5, title: 'Tejo', destination: 'lisbon' }),
        ]),
      ),
    )
    renderPage()
    await screen.findByText('Bohemia Week')

    const chips = screen.getByRole('group', { name: 'Countries' })
    expect(within(chips).getByRole('button', { name: 'United States' })).toBeInTheDocument()
    expect(within(chips).getByRole('button', { name: 'Russia' })).toBeInTheDocument()
    expect(within(chips).getByRole('button', { name: 'South Africa' })).toBeInTheDocument()
    expect(within(chips).getByRole('button', { name: 'France' })).toBeInTheDocument()
    expect(within(chips).getByRole('button', { name: 'Portugal' })).toBeInTheDocument()

    await user.type(screen.getByRole('combobox', { name: 'Country' }), 'US')
    expect(screen.getByText('Bohemia Week')).toBeInTheDocument()
    expect(screen.queryByText('Aloha')).not.toBeInTheDocument()

    await user.click(within(chips).getByRole('button', { name: 'Russia' }))
    expect(screen.getByText('Escape')).toBeInTheDocument()
    expect(screen.queryByText('Bohemia Week')).not.toBeInTheDocument()

    await user.click(within(chips).getByRole('button', { name: 'South Africa' }))
    expect(screen.getByText('New Start')).toBeInTheDocument()
    expect(screen.queryByText('Escape')).not.toBeInTheDocument()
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

    expect(await screen.findByRole('listitem')).toBeInTheDocument()
  })

  it('prevents selecting past departure dates and requires end date to be after start date', async () => {
    const today = localToday()
    const yesterday = addDays(today, -1)
    const start = addDays(today, 5)
    const end = addDays(today, 8)
    const laterStart = addDays(today, 10)

    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        jsonResponse([
          packageItem({
            id: 1,
            title: 'Upcoming trip',
            departures: [{ departureDate: addDays(today, 6), capacity: 10 }],
          }),
        ]),
      ),
    )

    renderPage()
    await screen.findByText('Upcoming trip')

    const departFrom = screen.getByLabelText('Departs from') as HTMLInputElement
    const departTo = screen.getByLabelText('Departs until') as HTMLInputElement

    // Yesterday is rejected as invalid and not applied
    fireEvent.change(departFrom, { target: { value: yesterday } })
    fireEvent.input(departFrom, { target: { value: yesterday } })
    expect(departFrom).toBeInvalid()

    // Selecting a valid start date (>= today) works and sets Departs until minimum to start + 1 day
    fireEvent.change(departFrom, { target: { value: start } })
    expect(departFrom).toHaveValue(start)
    expect(departFrom).toBeValid()

    // Same-day end date is invalid
    fireEvent.input(departTo, { target: { value: start } })
    expect(departTo).toBeInvalid()

    // Strictly later end date is accepted
    fireEvent.change(departTo, { target: { value: end } })
    expect(departTo).toHaveValue(end)
    expect(departTo).toBeValid()

    // Moving start date on or after the chosen end date clears the end date
    fireEvent.change(departFrom, { target: { value: laterStart } })
    expect(departFrom).toHaveValue(laterStart)
    expect(departTo).toHaveValue('')
  })
})
