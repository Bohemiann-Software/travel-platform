import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '../../api/client'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { AppRoutes } from '../../router'

const hotel = {
  id: 7, source: 'MOCK', externalId: 'a b', name: 'Harbour Inn', city: 'İzmir',
  country: 'TR', stars: 4, personalised: true, score: 0.81,
}
const trip = {
  id: 3, title: 'Tuscan weekend', destination: 'Florence', pricePerPerson: 349.5,
  currency: 'EUR', durationDays: 3, personalised: false,
}
const stay = 'checkIn=2027-03-12&checkOut=2027-03-16&adults=3&rooms=2&currency=TRY'

function response(data: unknown, status = 200) {
  return new Response(JSON.stringify({ success: status === 200, data, message: 'Please retry later.' }), { status })
}

function openPage(path: string, options: { guest?: boolean; hotels?: () => Response; packages?: () => Response; allPackages?: () => Response } = {}) {
  setToken(options.guest ? null : 'travel-token')
  const fetchMock = vi.fn(async (input: string, init: RequestInit) => {
    const { pathname } = new URL(input)
    switch (pathname) {
      case '/api/v1/auth/me':
        return response({ id: 5, firstName: 'Ada', lastName: 'Smith', roles: ['ROLE_USER'] })
      case '/api/v1/health':
        return response({ service: 'Travel', version: '1' })
      case '/api/v1/trips':
        return response([])
      case '/api/v1/bookings':
        return response([])
      case '/api/v1/recommendations/hotels':
        return options.hotels?.() ?? response([hotel])
      case '/api/v1/recommendations/packages':
        return options.packages?.() ?? response([trip])
      case '/api/v1/hotels/offers/MOCK/current':
        return response({ ...hotel, hotelId: null, name: 'Current hotel', externalId: 'current',
          ourRating: { average: null, count: 0 }, rooms: [], amenities: [], nights: 4 })
      case '/api/v1/packages':
        return options.allPackages?.() ?? response([])
      case '/api/v1/packages/3':
        return response({ ...trip, hotels: [], activities: [], departures: [], ourRating: { average: null, count: 0 } })
      case '/api/v1/reviews':
        return response({ content: [], totalPages: 0, totalElements: 0, rating: { average: null, count: 0 } })
      case '/api/v1/reviews/eligibility':
        return response({ eligible: false })
      case '/api/v1/users/me/preferences':
        return response({ budgetLevel: null, travelStyle: null, preferredCities: [], preferredAmenities: [] })
      default:
        throw new Error(`Unexpected ${init.method} ${pathname}`)
    }
  })
  vi.stubGlobal('fetch', fetchMock)
  render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>
        <ToastProvider><AppRoutes /></ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
  return fetchMock
}

afterEach(() => {
  vi.unstubAllGlobals()
  setToken(null)
})

describe('Travel recommendations', () => {
  it('suggests packages on the home page and links to preferences', async () => {
    const user = userEvent.setup()
    const requests = openPage('/', { packages: () => response([trip]), allPackages: () => response([
      { ...trip, hotels: [], activities: [], departures: [], ourRating: { average: null, count: 0 } },
    ]) })
    const packages = await screen.findByRole('region', { name: 'Popular packages' })
    expect(within(packages).getByRole('link', { name: /Tuscan weekend/ })).toHaveAttribute('href', '/packages/3')
    const calls = requests.mock.calls.filter(([url]) => url.includes('/recommendations/'))
    expect(calls).toHaveLength(1)
    expect(calls[0][1].headers).toMatchObject({ Authorization: 'Bearer travel-token' })
    await user.click(screen.getByRole('link', { name: 'Travel preferences' }))
    expect(await screen.findByLabelText('Budget level')).toBeVisible()
  })

  it('keeps the hotel search dates and occupancy, skips the open hotel and preserves rank order', async () => {
    const requests = openPage('/hotels/MOCK/current?' + stay, {
      hotels: () => response([
        { ...hotel, id: 1, externalId: 'current', name: 'Current hotel' },
        hotel,
        { ...hotel, id: 2, externalId: 'other', name: 'Second stay' },
      ]),
    })
    const rail = await screen.findByRole('region', { name: 'Hotels for you' })
    const links = within(rail).getAllByRole('link')
    expect(links[0]).toHaveAccessibleName(/Harbour Inn/)
    expect(links[0]).toHaveAttribute('href', '/hotels/MOCK/a%20b?' + stay)
    expect(links[1]).toHaveAccessibleName(/Second stay/)
    expect(rail).not.toHaveTextContent('Current hotel')
    const [url] = requests.mock.calls.find(([path]) => path.includes('/recommendations/hotels'))!
    expect(new URL(url).searchParams.get('limit')).toBe('6')
  })

  it('marks the popular hotels that fill up a personal list, and only those', async () => {
    openPage('/hotels?' + stay, { hotels: () => response([hotel, { ...hotel, id: 2, externalId: 'other', name: 'Second stay', personalised: false }]) })
    const rail = await screen.findByRole('region', { name: 'Hotels for you' })
    const [match, filler] = within(rail).getAllByRole('listitem')
    expect(match).not.toHaveTextContent('Popular choice')
    expect(filler).toHaveTextContent('Popular choice')
  })

  it('links to a package and removes that package from the detail page recommendations', async () => {
    const user = userEvent.setup()
    openPage('/packages', { packages: () => response([
      { ...trip, personalised: true },
      { ...trip, id: 4, title: 'Rome in a day', durationDays: 1, personalised: true },
    ]) })
    expect(await screen.findByRole('heading', { name: 'Travel packages' })).toBeVisible()
    await user.click(await screen.findByRole('link', { name: /Tuscan weekend/ }))
    expect(await screen.findByRole('heading', { name: 'Tuscan weekend' })).toBeVisible()
    const panel = await screen.findByRole('region', { name: 'Packages for you' })
    expect(panel).not.toHaveTextContent('Tuscan weekend')
    expect(panel).toHaveTextContent('1 day')
    expect(within(panel).getByRole('link', { name: /Rome in a day/ })).toHaveAttribute('href', '/packages/4')
  })

  it('does not request private data for a guest and retains the login return path', async () => {
    const requests = openPage('/packages/3', { guest: true })
    expect(await screen.findByRole('link', { name: 'Log in for recommendations' }))
      .toHaveAttribute('href', '/login?next=%2Fpackages%2F3')
    expect(requests.mock.calls.some(([url]) => url.includes('/recommendations/'))).toBe(false)
  })

  it('keeps a failure local and retries the hotel list', async () => {
    const user = userEvent.setup()
    const hotels = vi.fn(() => response([hotel])).mockReturnValueOnce(response(null, 503))
    openPage('/hotels?' + stay, { hotels })
    expect(await screen.findByRole('alert')).toHaveTextContent('Please retry later.')
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Harbour Inn')).toBeVisible()
  })

  it('shows an empty catalog without inventing offers', async () => {
    openPage('/packages', { packages: () => response([]) })
    expect(await screen.findByText('No packages to recommend right now.')).toBeVisible()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('shows popular hotels without a made-up nightly price on the hotel search page', async () => {
    openPage('/hotels?' + stay, { hotels: () => response([{ ...hotel, personalised: false }]) })
    const list = await screen.findByRole('region', { name: 'Popular hotels' })
    expect(within(list).getByRole('link', { name: /Harbour Inn/ })).toHaveAttribute('href', '/hotels/MOCK/a%20b?' + stay)
    expect(list).not.toHaveTextContent(/nightly|per night|% match/i)
  })
})
