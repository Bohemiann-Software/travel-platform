import { useEffect, useState } from 'react'
import { adminApi } from '../../api/admin'
import { useAuth } from '../../auth/auth-context'
import { Badge, Button, Input, PageHeader } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { AdminList, DataView } from './AdminList'
import { useAdminAction } from './useAdminAction'

function initials(first: string, last: string): string {
  return `${first.trim().charAt(0)}${last.trim().charAt(0)}`.toUpperCase() || '?'
}

function joined(value?: string): string {
  if (!value) return '–'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '–' : date.toISOString().slice(0, 10)
}

export function AdminUsersPage() {
  const { user } = useAuth()
  const [page, setPage] = useState(0)
  // what is typed in the box, and what is searched for (a moment after typing stops)
  const [typed, setTyped] = useState('')
  const [term, setTerm] = useState('')
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setTerm(typed)
      setPage(0)
    }, 300)
    return () => window.clearTimeout(timer)
  }, [typed])

  const state = useAsync(() => adminApi.users(page, term), [page, term])
  const action = useAdminAction(state.reload)
  return (
    <div className="admin-users">
      <PageHeader title="Users" subtitle="Find an account, close it for a while or remove it for good." />
      <div className="admin-users__search" role="search">
        <label htmlFor="admin-user-search">Search by name or email</label>
        <Input
          id="admin-user-search"
          type="search"
          placeholder="Ayşe, Yılmaz or ayse@example.com"
          value={typed}
          onChange={(event) => setTyped(event.target.value)}
        />
      </div>
      {action.dialog}
      <DataView state={state}>
        {(data) => (
          <AdminList
            data={data}
            caption={term ? 'Users found' : 'Users'}
            page={page}
            onPage={setPage}
            columns={[
              {
                key: 'name',
                header: 'Name',
                render: (u) => (
                  <span className="admin-person">
                    <span className="admin-person__avatar" aria-hidden="true">
                      {initials(u.firstName, u.lastName)}
                    </span>
                    <span className="admin-person__text">
                      <strong>{`${u.firstName} ${u.lastName}`}</strong>
                      <span>{u.email}</span>
                    </span>
                  </span>
                ),
              },
              { key: 'country', header: 'Country', render: (u) => u.country || '–' },
              {
                key: 'roles',
                header: 'Role',
                render: (u) => {
                  const admin = u.roles?.includes('ROLE_ADMIN')
                  return <Badge tone={admin ? 'info' : 'neutral'}>{admin ? 'Admin' : 'Traveller'}</Badge>
                },
              },
              { key: 'joined', header: 'Joined', render: (u) => joined(u.createdAt) },
              {
                key: 'status',
                header: 'Status',
                render: (u) => <Badge tone={u.active ? 'success' : 'muted'}>{u.active ? 'Active' : 'Inactive'}</Badge>,
              },
              {
                key: 'actions',
                header: 'Account',
                render: (u) => {
                  if (u.id === user?.id) return 'Your account'
                  const label = u.active ? 'Deactivate' : 'Reactivate'
                  const isAdmin = u.roles?.includes('ROLE_ADMIN')
                  return (
                    <span className="admin-row-actions">
                      <Button
                        size="sm"
                        variant="secondary"
                        onClick={() =>
                          action.confirm({
                            label,
                            message: `${label} the account for ${u.email}?`,
                            run: () => adminApi.setUserActive(u.id, !u.active),
                          })
                        }
                      >
                        {label}
                      </Button>
                      {isAdmin ? null : (
                        <Button
                          size="sm"
                          variant="danger"
                          aria-label={`Delete the account of ${u.email}`}
                          onClick={() =>
                            action.confirm({
                              label: 'Delete account',
                              message: `Delete the account of ${u.firstName} ${u.lastName} (${u.email}) for good? Their trips, reviews and emails are removed and this cannot be undone. Finished bookings stay for the records without their name.`,
                              run: () => adminApi.deleteUser(u.id),
                            })
                          }
                        >
                          Delete
                        </Button>
                      )}
                    </span>
                  )
                },
              },
            ]}
          />
        )}
      </DataView>
    </div>
  )
}
