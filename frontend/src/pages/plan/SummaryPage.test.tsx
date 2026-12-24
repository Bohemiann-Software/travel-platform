import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import { jsonResponse, offer } from '../flights/test-data'
import { chooseFlight, chooseHotel, readPlan } from './plan-store'
import { SummaryPage } from './SummaryPage'

vi.mock('../../auth/auth-context', () => ({ useAuth: () => ({ isAuthenticated: true }) }))

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/summary']}>
      <ToastProvider>
        <Routes>
          <Route path="/summary" element={<SummaryPage />} />
          <Route path="/bookings" element={<p>my bookings page</p>} />
        </Routes>
      </ToastProvider>
    </MemoryRouter>,
  )
}

describe('SummaryPage', () => {
  beforeEach(() => window.sessionStorage.clear())
  afterEach(() => vi.unstubAllGlobals())

  it('says so when nothing was chosen', () => {
    renderPage()
    expect(screen.getByText('Nothing chosen yet')).toBeInTheDocument()
  })

  it('shows the flight and the total, and can drop the flight again', async () => {
    chooseFlight(offer(), 2)
    const user = userEvent.setup()
    renderPage()

    expect(screen.getByRole('heading', { name: 'Flight' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Pay now' })).toBeEnabled()
    expect(screen.getByRole('link', { name: 'Add a hotel' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Remove' }))
    expect(screen.getByText('Nothing chosen yet')).toBeInTheDocument()
    expect(readPlan().flight).toBeUndefined()
  })

  it('pay later makes the booking, forgets the plan and opens My bookings', async () => {
    chooseFlight(offer(), 2)
    const posts: string[] = []
    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL | Request, init?: RequestInit) => {
        if (init?.method === 'POST') {
          posts.push(`${new URL(String(input)).pathname} ${String(init.body)}`)
          return Promise.resolve(jsonResponse({ id: 31, status: 'PENDING_PAYMENT' }))
        }
        return Promise.resolve(jsonResponse([]))
      }),
    )
    const user = userEvent.setup()
    renderPage()

    await user.click(screen.getByRole('button', { name: 'Pay later' }))

    expect(await screen.findByText('my bookings page')).toBeInTheDocument()
    expect(posts).toHaveLength(1)
    expect(posts[0]).toContain('/api/v1/bookings')
    expect(posts[0]).toContain('"itemType":"FLIGHT"')
    expect(posts[0]).toContain('"travelerCount":2')
    expect(readPlan()).toEqual({})
  })

  it('sends the traveller to the saved bookings when the payment cannot be started', async () => {
    chooseFlight(offer(), 1)
    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL | Request, init?: RequestInit) => {
        const path = new URL(String(input)).pathname
        if (init?.method === 'POST' && path.endsWith('/payments')) {
          return Promise.reject(new TypeError('Failed to fetch'))
        }
        return Promise.resolve(jsonResponse(init?.method === 'POST' ? { id: 31, status: 'PENDING_PAYMENT' } : []))
      }),
    )
    const user = userEvent.setup()
    renderPage()

    await user.click(screen.getByRole('button', { name: 'Pay now' }))

    // the bookings exist and the plan is spent, so staying would show an empty trip
    expect(await screen.findByText('my bookings page')).toBeInTheDocument()
  })

  it('pays a flight and a stay with one checkout', async () => {
    chooseFlight(offer(), 1)
    chooseHotel(
      {
        hotelId: 1,
        name: 'Casa do Mercado',
        offer: { offerId: 'room-1', roomName: 'Double Room', totalAmount: 100, nightlyAmount: 50, currency: offer().currency },
      } as never,
      { checkIn: '2099-03-16', checkOut: '2099-03-18' } as never,
    )
    const posts: string[] = []
    let made = 30
    vi.stubGlobal(
      'fetch',
      vi.fn((input: string | URL | Request, init?: RequestInit) => {
        const path = new URL(String(input)).pathname
        if (init?.method !== 'POST') return Promise.resolve(jsonResponse([]))
        posts.push(`${path} ${String(init.body)}`)
        return Promise.resolve(
          path.endsWith('/bookings')
            ? jsonResponse({ id: ++made, status: 'PENDING_PAYMENT' })
            : jsonResponse({ paymentId: 1, status: 'PENDING', paymentPageUrl: '#paid' }),
        )
      }),
    )
    const user = userEvent.setup()
    renderPage()

    expect(screen.getByText('Pay later keeps the booking for up to 1 hour.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Pay now' }))

    await vi.waitFor(() => expect(posts).toHaveLength(3))
    expect(posts[2]).toBe('/api/v1/payments {"bookingIds":[31,32]}')
  })
})
