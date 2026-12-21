import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { setToken } from '../api/client'
import type { UserResponse } from '../api/types'
import { AuthProvider } from '../auth/AuthProvider'
import { ToastProvider } from '../components'
import { ProfilePage } from './ProfilePage'

function jsonResponse(data: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function Elsewhere() {
  return <p data-testid="location">{useLocation().pathname}</p>
}

function renderProfile(initialEntry = '/profile') {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route path="/profile" element={<ProfilePage />} />
            <Route path="/checkout/:bookingId" element={<Elsewhere />} />
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

function stubUser(initial: Partial<UserResponse> = {}) {
  const baseUser: UserResponse = {
    id: 1,
    email: 'ada@example.com',
    firstName: 'Ada',
    lastName: 'Traveller',
    phoneNumber: null,
    identityNumber: null,
    address: null,
    city: null,
    country: null,
    paymentProfileComplete: false,
    roles: ['ROLE_USER'],
    ...initial,
  }

  const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
    const pathname = new URL(String(input)).pathname
    if (pathname === '/api/v1/auth/me') {
      return Promise.resolve(jsonResponse(baseUser))
    }
    if (pathname === '/api/v1/users/me' && init?.method === 'PUT') {
      const body = JSON.parse(String(init.body ?? '{}'))
      const updated: UserResponse = {
        ...baseUser,
        ...body,
        paymentProfileComplete: Boolean(
          body.phoneNumber && body.identityNumber && body.address && body.city && body.country,
        ),
      }
      return Promise.resolve(jsonResponse(updated, 200, 'Profile updated successfully'))
    }
    return Promise.resolve(jsonResponse(null, 404, 'Not found'))
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

describe('ProfilePage', () => {
  beforeEach(() => {
    window.localStorage.clear()
    setToken('traveller-token')
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('shows side-by-side personal and billing cards without auth shell styling', async () => {
    stubUser()
    const { container } = renderProfile()

    expect(await screen.findByDisplayValue('Ada')).toBeInTheDocument()
    expect(screen.getByDisplayValue('Traveller')).toBeInTheDocument()
    expect(screen.getByDisplayValue('ada@example.com')).toBeDisabled()
    expect(screen.getByRole('heading', { name: 'Personal details' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Billing & checkout details' })).toBeInTheDocument()
    expect(screen.getByText('Ada Traveller · ada@example.com')).toBeInTheDocument()
    expect(screen.getByText('Billing details incomplete')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'My bookings' })).toBeNull()
    expect(screen.queryByRole('link', { name: 'My trips' })).toBeNull()
    expect(screen.queryByRole('link', { name: 'Reset password' })).toBeNull()
    expect(screen.getAllByRole('button', { name: 'Save profile' })).toHaveLength(1)
    expect(container.querySelector('.auth__card')).toBeNull()
    expect(container.querySelectorAll('.profile-grid > .card')).toHaveLength(2)
  })

  it('shows back to checkout action when ?next is set', async () => {
    stubUser()
    renderProfile('/profile?next=%2Fcheckout%2F7')

    expect(await screen.findByDisplayValue('Ada')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to checkout' })).toHaveAttribute(
      'href',
      '/checkout/7',
    )
  })

  it('allows partial saves and updates the auth user state', async () => {
    const user = userEvent.setup()
    const fetchMock = stubUser()
    renderProfile()

    await screen.findByDisplayValue('Ada')
    await user.type(screen.getByLabelText(/City/i), 'Istanbul')
    await user.click(screen.getByRole('button', { name: 'Save profile' }))

    await waitFor(() => {
      const putCall = fetchMock.mock.calls.find(
        ([url, init]) =>
          new URL(String(url)).pathname === '/api/v1/users/me' && init?.method === 'PUT',
      )
      expect(putCall).toBeDefined()
      expect(JSON.parse(String(putCall![1]!.body))).toMatchObject({
        firstName: 'Ada',
        lastName: 'Traveller',
        city: 'Istanbul',
      })
    })
    expect(await screen.findByText('Profile details saved.')).toBeInTheDocument()
    expect(screen.getByText('Billing details incomplete')).toBeInTheDocument()
  })

  it('redirects back to checkout when ?next is set and all billing fields are completed', async () => {
    const user = userEvent.setup()
    stubUser()
    renderProfile('/profile?next=%2Fcheckout%2F7')

    await screen.findByDisplayValue('Ada')
    await user.type(screen.getByLabelText(/Phone number/i), '+905350000000')
    await user.type(screen.getByLabelText(/Identity number/i), '74300864791')
    await user.type(screen.getByLabelText(/Address/i), 'Bagdat Cad. No:1')
    await user.type(screen.getByLabelText(/City/i), 'Istanbul')
    await user.type(screen.getByLabelText(/Country/i), 'Turkey')
    await user.click(screen.getByRole('button', { name: 'Save profile' }))

    expect(await screen.findByTestId('location')).toHaveTextContent('/checkout/7')
  })

  it('lets the traveller choose where they travel from', async () => {
    stubUser()
    renderProfile()
    await screen.findByDisplayValue('Ada')
    window.localStorage.removeItem('travel-platform.origin-country')
    const select = screen.getByLabelText('I travel from')
    await userEvent.setup().selectOptions(select, 'DE')
    expect(window.localStorage.getItem('travel-platform.origin-country')).toBe('DE')
  })
})
