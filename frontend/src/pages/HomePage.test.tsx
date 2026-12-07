import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../auth/AuthProvider'
import { ToastProvider } from '../components'
import { HomePage } from './HomePage'

function renderHome() {
  return render(
    <MemoryRouter>
      <AuthProvider>
        <ToastProvider>
          <HomePage />
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('HomePage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('shows the backend health reported by the API (WBS-13.6 completion condition)', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response(
          JSON.stringify({
            success: true,
            message: 'Service is running healthy',
            data: { status: 'UP', service: 'travel-platform-backend', version: '1.0.0' },
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        ),
      ),
    )

    renderHome()

    expect(
      await screen.findByText('travel-platform-backend 1.0.0 — UP'),
    ).toBeInTheDocument()
  })

  it('reports an unreachable backend instead of staying blank', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    renderHome()

    expect(await screen.findByText(/Backend unreachable/)).toBeInTheDocument()
  })

  it('offers the three search types', () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))
    renderHome()

    expect(screen.getByRole('tab', { name: 'Flights' })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Hotels' })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Packages' })).toBeInTheDocument()
  })
})
