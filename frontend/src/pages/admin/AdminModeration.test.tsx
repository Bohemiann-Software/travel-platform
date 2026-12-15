import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { adminApi } from '../../api/admin'
import { AdminBookingsPage } from './AdminBookingsPage'
import { AdminReviewsPage } from './AdminReviewsPage'

vi.mock('../../api/admin', () => ({
  adminApi: {
    bookings: vi.fn(),
    refunds: vi.fn(),
    retryRefund: vi.fn(),
    reviews: vi.fn(),
    deleteReview: vi.fn(),
  },
}))

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(adminApi.bookings).mockResolvedValue({ items: [], totalPages: 0 })
})

it('hides the retry action until the payment workflow is available', async () => {
  vi.mocked(adminApi.refunds).mockResolvedValue({
    available: true,
    retryAvailable: false,
    page: { totalPages: 1, items: [{ id: 7, bookingId: 3, amount: 12, currency: 'TRY' }] },
  })
  render(<AdminBookingsPage />)
  expect(await screen.findByText('Payment service retry unavailable')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Retry refund' })).not.toBeInTheDocument()
})

it('deletes a published review through the review module after confirmation', async () => {
  const user = userEvent.setup()
  vi.mocked(adminApi.reviews)
    .mockResolvedValueOnce({
      available: true,
      page: { totalPages: 1, items: [{ id: 22, userId: 5, rating: 3, comment: 'Example' }] },
    })
    .mockResolvedValue({ available: true, page: { totalPages: 0, items: [] } })
  render(<AdminReviewsPage />)
  await user.click(await screen.findByRole('button', { name: 'Delete review' }))
  expect(adminApi.deleteReview).not.toHaveBeenCalled()
  await user.click(
    within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete review' }),
  )
  expect(adminApi.deleteReview).toHaveBeenCalledWith(22)
  expect(await screen.findByText('No published reviews to show')).toBeInTheDocument()
})
