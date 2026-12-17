import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { adminApi } from '../../api/admin'
import { AdminActivitiesPage } from './AdminActivitiesPage'

vi.mock('../../api/admin', () => ({
  adminApi: { activities: vi.fn(), createActivity: vi.fn(), deactivateActivity: vi.fn() },
}))

const walk = {
  id: 7,
  name: 'Museum walk',
  city: 'Istanbul',
  durationMinutes: 15,
  price: 0,
  currency: 'TRY',
  active: true,
  description: null,
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(adminApi.activities).mockResolvedValue({ items: [walk], totalPages: 1 })
})

it('shows activity IDs for package references', async () => {
  render(<AdminActivitiesPage />)

  const row = await screen.findByRole('row', { name: /Museum walk/ })
  expect(within(row).getByText('7')).toBeInTheDocument()
})

it('retires the selected activity only after confirmation and reloads the table', async () => {
  const user = userEvent.setup()
  render(<AdminActivitiesPage />)
  await user.click(await screen.findByRole('button', { name: 'Deactivate' }))
  expect(adminApi.deactivateActivity).not.toHaveBeenCalled()
  vi.mocked(adminApi.activities).mockResolvedValue({
    items: [{ ...walk, active: false }],
    totalPages: 1,
  })
  await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Deactivate' }))
  expect(adminApi.deactivateActivity).toHaveBeenCalledWith(7)
  expect(await screen.findByText('Inactive')).toBeInTheDocument()
})

it('submits a free 15-minute activity through the API', async () => {
  const user = userEvent.setup()
  render(<AdminActivitiesPage />)
  await user.click(screen.getByRole('button', { name: 'Add activity' }))
  await user.type(screen.getByLabelText(/Name/), 'Park walk')
  await user.type(screen.getByLabelText(/City/), 'Izmir')
  await user.type(screen.getByLabelText(/Duration/), '15')
  await user.type(screen.getByLabelText(/Price/), '0')
  await user.type(screen.getByLabelText(/Currency/), 'TRY')
  await user.click(screen.getByRole('button', { name: 'Save activity' }))
  expect(adminApi.createActivity).toHaveBeenCalledWith({
    name: 'Park walk',
    city: 'Izmir',
    durationMinutes: 15,
    price: 0,
    currency: 'TRY',
    description: null,
  })
})
