import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { adminApi } from '../../api/admin'
import { AdminBookingsPage } from './AdminBookingsPage'

vi.mock('../../api/admin', () => ({
  adminApi: { bookings: vi.fn(), refunds: vi.fn(), retryRefund: vi.fn(), cancelBooking: vi.fn(), completeBooking: vi.fn() },
}))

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

const row = (id: number, status: 'PENDING_PAYMENT' | 'CONFIRMED' | 'CANCELLED') => ({
  id, status, bookingNumber: `PRN-${id}`, userId: 9, itemType: 'HOTEL' as const,
  serviceStartDate: '2027-01-12', serviceEndDate: '2027-01-14', totalAmount: 100, currency: 'EUR',
})

it('offers the actions that the status allows and asks before doing one', async () => {
  const user = userEvent.setup()
  vi.mocked(adminApi.bookings).mockResolvedValue({
    items: [row(1, 'PENDING_PAYMENT'), row(2, 'CONFIRMED'), row(3, 'CANCELLED')],
    totalPages: 1,
  })
  vi.mocked(adminApi.cancelBooking).mockResolvedValue(undefined)
  vi.mocked(adminApi.completeBooking).mockResolvedValue(undefined)
  render(<AdminBookingsPage />)
  await screen.findByText('PRN-1')
  expect(screen.getByRole('button', { name: 'Cancel PRN-1' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Mark PRN-1 completed' })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Cancel PRN-3' })).not.toBeInTheDocument()

  await user.click(screen.getByRole('button', { name: 'Cancel PRN-2' }))
  const dialog = await screen.findByRole('dialog')
  expect(within(dialog).getByText(/refunded in full/)).toBeInTheDocument()
  expect(adminApi.cancelBooking).not.toHaveBeenCalled()
  await user.click(within(dialog).getByRole('button', { name: 'Cancel booking' }))
  await waitFor(() => expect(adminApi.cancelBooking).toHaveBeenCalledWith(2))

  await user.click(await screen.findByRole('button', { name: 'Mark PRN-2 completed' }))
  await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Mark completed' }))
  await waitFor(() => expect(adminApi.completeBooking).toHaveBeenCalledWith(2))
})
