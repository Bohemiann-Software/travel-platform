import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import { jsonResponse, offer } from '../flights/test-data'
import { chooseFlight, readPlan } from './plan-store'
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
})
