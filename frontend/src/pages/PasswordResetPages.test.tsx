import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../components'
import { ForgotPasswordPage } from './ForgotPasswordPage'
import { ResetPasswordPage } from './ResetPasswordPage'

function jsonResponse(data: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function LoginStub() {
  return <p data-testid="location">{useLocation().pathname}</p>
}

function renderRoutes(initialEntry: string) {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <ToastProvider>
        <Routes>
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
          <Route path="/reset-password" element={<ResetPasswordPage />} />
          <Route path="/login" element={<LoginStub />} />
        </Routes>
      </ToastProvider>
    </MemoryRouter>,
  )
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('ForgotPasswordPage and ResetPasswordPage', () => {
  it('submits email on forgot-password and shows generic confirmation', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(null, 200, 'Sent'))
    vi.stubGlobal('fetch', fetchMock)

    renderRoutes('/forgot-password')
    const user = userEvent.setup()

    await user.type(screen.getByLabelText(/Email/i), 'ada@example.com')
    await user.click(screen.getByRole('button', { name: 'Send reset link' }))

    expect(await screen.findByText(/we sent a password reset link/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Return to sign in' })).toHaveAttribute('href', '/login')
    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toMatch(/\/api\/v1\/auth\/forgot-password$/)
    expect(JSON.parse(init.body)).toEqual({ email: 'ada@example.com' })
  })

  it('shows missing-token error when /reset-password has no token query param', () => {
    renderRoutes('/reset-password')
    expect(screen.getByRole('alert')).toHaveTextContent(/missing a token/i)
    expect(screen.getByRole('link', { name: 'Request a new reset link' })).toHaveAttribute('href', '/forgot-password')
  })

  it('validates password confirmation locally and submits token + newPassword on reset-password', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(null, 200, 'Reset complete'))
    vi.stubGlobal('fetch', fetchMock)

    renderRoutes('/reset-password?token=raw-tok-123')
    const user = userEvent.setup()

    await user.type(screen.getByLabelText(/^New password/i), 'NewPassword123!')
    await user.type(screen.getByLabelText(/Confirm new password/i), 'Different123!')
    await user.click(screen.getByRole('button', { name: 'Reset password' }))

    expect(screen.getByText('Passwords do not match.')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()

    await user.clear(screen.getByLabelText(/Confirm new password/i))
    await user.type(screen.getByLabelText(/Confirm new password/i), 'NewPassword123!')
    await user.click(screen.getByRole('button', { name: 'Reset password' }))

    await waitFor(() => {
      expect(screen.getByTestId('location')).toHaveTextContent('/login')
    })
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toMatch(/\/api\/v1\/auth\/reset-password$/)
    expect(JSON.parse(init.body)).toEqual({ token: 'raw-tok-123', newPassword: 'NewPassword123!' })
  })

  it('renders backend invalid-token error with link to request a new link', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(jsonResponse(null, 400, 'Invalid or expired password reset link')),
    )

    renderRoutes('/reset-password?token=expired-tok')
    const user = userEvent.setup()

    await user.type(screen.getByLabelText(/^New password/i), 'NewPassword123!')
    await user.type(screen.getByLabelText(/Confirm new password/i), 'NewPassword123!')
    await user.click(screen.getByRole('button', { name: 'Reset password' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid or expired password reset link')
    expect(screen.getByRole('link', { name: 'Request a new reset link' })).toHaveAttribute('href', '/forgot-password')
  })
})
