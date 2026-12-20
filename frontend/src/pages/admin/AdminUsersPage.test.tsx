import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { adminApi } from '../../api/admin'
import { AdminUsersPage } from './AdminAccountsPage'

vi.mock('../../api/admin', () => ({
  adminApi: { users: vi.fn(), setUserActive: vi.fn(), deleteUser: vi.fn() },
}))
vi.mock('../../auth/auth-context', () => ({ useAuth: () => ({ user: { id: 1 } }) }))

const me = { id: 1, email: 'admin@x.test', firstName: 'Ada', lastName: 'Admin', active: true, roles: ['ROLE_ADMIN'] }
const ayse = {
  id: 2, email: 'ayse@x.test', firstName: 'Ayşe', lastName: 'Yılmaz', active: true, roles: ['ROLE_USER'], country: 'Türkiye',
}
const otherAdmin = { id: 3, email: 'boss@x.test', firstName: 'Bo', lastName: 'Ss', active: true, roles: ['ROLE_ADMIN'] }

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(adminApi.users).mockResolvedValue({ items: [me, ayse, otherAdmin], totalPages: 1 })
})

it('searches by name or email a moment after typing stops', async () => {
  const user = userEvent.setup()
  render(<AdminUsersPage />)
  await screen.findByText('ayse@x.test')
  await user.type(screen.getByRole('searchbox', { name: /Search by name or email/ }), 'ayse')
  await waitFor(() => expect(adminApi.users).toHaveBeenLastCalledWith(0, 'ayse'))
})

it('deletes an account for good only after the admin confirms', async () => {
  const user = userEvent.setup()
  vi.mocked(adminApi.deleteUser).mockResolvedValue(undefined)
  render(<AdminUsersPage />)
  await screen.findByText('ayse@x.test')
  await user.click(screen.getByRole('button', { name: 'Delete the account of ayse@x.test' }))
  const dialog = await screen.findByRole('dialog')
  expect(within(dialog).getByText(/for good/)).toBeInTheDocument()
  expect(adminApi.deleteUser).not.toHaveBeenCalled()
  await user.click(within(dialog).getByRole('button', { name: 'Delete account' }))
  await waitFor(() => expect(adminApi.deleteUser).toHaveBeenCalledWith(2))
})

it('offers no delete for your own account or for another admin', async () => {
  render(<AdminUsersPage />)
  await screen.findByText('ayse@x.test')
  expect(screen.getByText('Your account')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Delete the account of boss@x.test' })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Delete the account of admin@x.test' })).not.toBeInTheDocument()
})
