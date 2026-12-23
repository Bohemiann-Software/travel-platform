import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '../api/client'
import { AuthProvider } from '../auth/AuthProvider'
import { ToastProvider } from '../components'
import { ProfilePage } from './ProfilePage'
import { RegisterPage } from './RegisterPage'

const ada = { id: 7, email: 'ada@example.org', firstName: 'Ada', lastName: 'Smith', roles: ['ROLE_USER'] }
const none = { budgetLevel: null, travelStyle: null, preferredCities: [], preferredAmenities: [] }

async function signUp() {
  vi.stubGlobal('fetch', async (url: string, init: RequestInit) => {
    const { pathname } = new URL(url)
    const data = pathname.endsWith('/auth/register') ? { token: 'new-token', tokenType: 'Bearer', user: ada }
      : pathname.endsWith('/auth/me') ? ada
      : pathname.endsWith('/cities') ? ['Rome']
      : init.method === 'PUT' ? JSON.parse(String(init.body)) : none
    return new Response(JSON.stringify({ success: true, data, message: 'Success' }))
  })
  const user = userEvent.setup()
  render(
    <MemoryRouter initialEntries={['/register']}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/register" element={<RegisterPage />} />
            <Route path="/profile" element={<ProfilePage />} />
            <Route path="/" element={<p>home page</p>} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
  await user.type(screen.getByLabelText(/First name/), 'Ada')
  await user.type(screen.getByLabelText(/Last name/), 'Smith')
  await user.type(screen.getByLabelText(/Email/), 'ada@example.org')
  await user.type(screen.getByLabelText(/Password/), 'long-password')
  await user.click(screen.getByRole('button', { name: 'Create account' }))
  expect(await screen.findByLabelText('Budget level')).toBeVisible()
  return user
}

describe('Travel preferences after sign up', () => {
  beforeEach(() => setToken(null))
  afterEach(() => {
    vi.unstubAllGlobals()
    setToken(null)
  })

  it('asks a new traveller for their preferences and goes home once they are saved', async () => {
    const user = await signUp()
    await user.selectOptions(screen.getByLabelText('Budget level'), '3')
    await user.click(screen.getByRole('button', { name: 'Save preferences' }))
    expect(await screen.findByText('home page')).toBeInTheDocument()
  })

  it('can be skipped', async () => {
    const user = await signUp()
    await user.click(screen.getByRole('link', { name: 'Skip for now' }))
    expect(await screen.findByText('home page')).toBeInTheDocument()
  })
})
