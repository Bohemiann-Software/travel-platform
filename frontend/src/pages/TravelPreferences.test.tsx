import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '../api/client'
import { AuthProvider } from '../auth/AuthProvider'
import { ToastProvider } from '../components'
import { ProfilePage } from './ProfilePage'

const path = '/api/v1/users/me/preferences'
const saved = {
  budgetLevel: 3,
  travelStyle: 'CULTURE',
  preferredCities: ['Rome', 'İzmir'],
  preferredAmenities: ['POOL'],
}
const empty = {
  budgetLevel: null,
  travelStyle: null,
  preferredCities: [],
  preferredAmenities: [],
}

function response(data: unknown, status = 200, message = 'Success') {
  return new Response(JSON.stringify({ success: status < 400, data, message }), { status })
}

function renderProfile(preferences = vi.fn(async (init: RequestInit) =>
  response(init.method === 'PUT' ? JSON.parse(String(init.body)) : saved),
)) {
  vi.stubGlobal('fetch', async (url: string, init: RequestInit) => {
    const pathname = new URL(url).pathname
    if (pathname === '/api/v1/auth/me') {
      return response({ id: 7, email: 'ada@example.org', firstName: 'Ada', lastName: 'Smith', roles: ['ROLE_USER'] })
    }
    if (pathname === path) return preferences(init)
    if (pathname === `${path}/cities`) return response(['Paris', 'Rome'])
    return response(null, 404, 'Not found')
  })
  render(
    <MemoryRouter initialEntries={['/profile?next=%2Fcheckout%2F7']}>
      <AuthProvider>
        <ToastProvider><ProfilePage /></ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
  return preferences
}

async function openPreferences(user: ReturnType<typeof userEvent.setup>) {
  await user.click(await screen.findByRole('tab', { name: 'Travel preferences' }))
}

describe('Travel preferences on the profile', () => {
  beforeEach(() => setToken('traveler-token'))
  afterEach(() => {
    vi.unstubAllGlobals()
    setToken(null)
  })

  it('loads on demand, shows the saved choices and preserves both drafts across tabs', async () => {
    const user = userEvent.setup()
    const requests = renderProfile()
    await user.type(await screen.findByDisplayValue('Ada'), ' Maria')
    expect(requests).not.toHaveBeenCalled()
    await openPreferences(user)
    expect(await screen.findByLabelText('Budget level')).toHaveValue('3')
    expect(screen.getByLabelText('Travel style')).toHaveValue('CULTURE')
    expect(screen.getByLabelText('Swimming pool')).toBeChecked()
    expect(screen.getByText('İzmir')).toBeVisible()
    expect(requests).toHaveBeenCalledWith(expect.objectContaining({
      method: 'GET', headers: expect.objectContaining({ Authorization: 'Bearer traveler-token' }),
    }))
    await user.click(screen.getByLabelText('Wi-Fi'))
    await user.click(screen.getByRole('tab', { name: 'Account' }))
    expect(screen.getByDisplayValue('Ada Maria')).toBeVisible()
    await user.keyboard('{ArrowRight}')
    expect(screen.getByLabelText('Wi-Fi')).toBeChecked()
    expect(requests).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('link', { name: 'Back to checkout' })).toHaveAttribute('href', '/checkout/7')
  })

  it('suggests the known cities and says which city is not known', async () => {
    const user = userEvent.setup()
    renderProfile(vi.fn(async (init: RequestInit) =>
      init.method === 'PUT' ? response(null, 400, 'Unknown city: asdf') : response(saved)))
    await openPreferences(user)
    const cities = await screen.findByLabelText('Preferred cities')
    await waitFor(() => expect(document.querySelectorAll('#known-cities option')).toHaveLength(2))
    expect(cities).toHaveAttribute('list', 'known-cities')
    await user.type(cities, 'asdf')
    await user.click(screen.getByRole('button', { name: 'Save preferences' }))
    expect(await screen.findByText('Unknown city: asdf')).toBeVisible()
  })

  it('sends all four fields, trims cities, avoids duplicates and includes an unfinished city on save', async () => {
    const user = userEvent.setup()
    const requests = renderProfile()
    await openPreferences(user)
    await user.selectOptions(await screen.findByLabelText('Budget level'), '5')
    await user.selectOptions(screen.getByLabelText('Travel style'), 'FAMILY')
    await user.click(screen.getByRole('button', { name: 'Remove Rome' }))
    const cities = screen.getByLabelText('Preferred cities')
    await user.type(cities, '  Paris {Enter}paris{Enter}Madrid')
    await user.click(screen.getByLabelText('Wi-Fi'))
    await user.click(screen.getByRole('button', { name: 'Save preferences' }))
    expect(await screen.findByText('Travel preferences saved.')).toBeVisible()
    expect(requests).toHaveBeenCalledTimes(2)
    const update = requests.mock.calls[1]![0]
    expect(update.method).toBe('PUT')
    expect(JSON.parse(String(update.body))).toEqual({
      budgetLevel: 5, travelStyle: 'FAMILY', preferredCities: ['İzmir', 'Paris', 'Madrid'],
      preferredAmenities: ['POOL', 'WIFI'],
    })
    expect(screen.getByText('Madrid')).toBeVisible()
  })

  it('clears all choices only after saving', async () => {
    const user = userEvent.setup()
    const requests = renderProfile()
    await openPreferences(user)
    await user.click(await screen.findByRole('button', { name: 'Clear all' }))
    expect(requests).toHaveBeenCalledTimes(1)
    expect(screen.getByLabelText('Travel style')).toHaveValue('')
    expect(screen.getByLabelText('Budget level')).toHaveValue('')
    expect(screen.getByLabelText('Swimming pool')).not.toBeChecked()
    await user.click(screen.getByRole('button', { name: 'Save preferences' }))
    expect(JSON.parse(String(requests.mock.calls[1]![0].body))).toEqual(empty)
  })

  it('blocks overwrites after a failed load and allows retry', async () => {
    const user = userEvent.setup()
    const requests = renderProfile()
    requests.mockResolvedValueOnce(response(null, 503, 'Preferences unavailable'))
    await openPreferences(user)
    expect(await screen.findByRole('alert')).toHaveTextContent('Preferences unavailable')
    expect(screen.queryByRole('button', { name: 'Save preferences' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByLabelText('Budget level')).toHaveValue('3')
  })

  it('keeps a partial selection after a failed save and uses the server response on retry', async () => {
    const user = userEvent.setup()
    const requests = renderProfile()
    requests.mockResolvedValueOnce(response(empty))
    await openPreferences(user)
    const input = await screen.findByLabelText('Preferred cities')
    await user.type(input, 'London')
    await user.click(screen.getByRole('button', { name: 'Add' }))
    requests.mockResolvedValueOnce(response(null, 500, 'Could not save'))
    await user.click(screen.getByRole('button', { name: 'Save preferences' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not save')
    expect(screen.getByText('London')).toBeVisible()
    requests.mockResolvedValueOnce(response({ ...empty, preferredCities: ['LONDON'] }))
    await user.click(screen.getByRole('button', { name: 'Save preferences' }))
    await waitFor(() => expect(screen.getByText('LONDON')).toBeVisible())
    expect(JSON.parse(String(requests.mock.calls[2]![0].body))).toEqual({ ...empty, preferredCities: ['London'] })
  })
})
