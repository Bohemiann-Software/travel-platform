import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { adminApi } from '../../api/admin'
import { AdminBookingsPage } from './AdminBookingsPage'

vi.mock('../../api/admin', () => ({ adminApi: { bookings: vi.fn(), refunds: vi.fn(), retryRefund: vi.fn() } }))

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(adminApi.bookings).mockResolvedValue({ items: [], totalPages: 0 })
  vi.mocked(adminApi.refunds).mockResolvedValue({ available: false, retryAvailable: false, page: { items: [], totalPages: 0 } })
})

it('searches by PRN reference a moment after typing stops', async () => {
  const user = userEvent.setup()
  render(<AdminBookingsPage />)
  await user.type(screen.getByRole('searchbox', { name: /Search by reference/ }), 'P4S4')
  await waitFor(() => expect(adminApi.bookings).toHaveBeenLastCalledWith(0, 'P4S4', ''))
})

it('searches by user ID, taking digits only', async () => {
  const user = userEvent.setup()
  render(<AdminBookingsPage />)
  await user.type(screen.getByRole('searchbox', { name: /Search by user ID/ }), '1a3')
  await waitFor(() => expect(adminApi.bookings).toHaveBeenLastCalledWith(0, '', '13'))
})
