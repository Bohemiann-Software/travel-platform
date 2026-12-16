import { useState } from 'react'
import { adminApi } from '../../api/admin'
import { useAuth } from '../../auth/auth-context'
import { Button, PageHeader } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { AdminList, DataView } from './AdminList'
import { useAdminAction } from './useAdminAction'

export function AdminUsersPage() {
  const { user } = useAuth()
  const [page, setPage] = useState(0)
  const state = useAsync(() => adminApi.users(page), [page])
  const action = useAdminAction(state.reload)
  return (
    <>
      <PageHeader title="Users" />
      {action.dialog}
      <DataView state={state}>
        {(data) => (
          <AdminList
            data={data}
            caption="Users"
            page={page}
            onPage={setPage}
            columns={[
              { key: 'name', header: 'Name', render: (u) => `${u.firstName} ${u.lastName}` },
              { key: 'email', header: 'Email', render: (u) => u.email },
              {
                key: 'roles',
                header: 'Roles',
                render: (u) => u.roles?.map((role) => role.replace(/^ROLE_/, '')).join(', '),
              },
              {
                key: 'status',
                header: 'Status',
                render: (u) => (u.active ? 'Active' : 'Inactive'),
              },
              {
                key: 'actions',
                header: 'Account access',
                render: (u) => {
                  if (u.id === user?.id) return 'Your account'
                  const label = u.active ? 'Deactivate' : 'Reactivate'
                  return (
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
                  )
                },
              },
            ]}
          />
        )}
      </DataView>
    </>
  )
}
