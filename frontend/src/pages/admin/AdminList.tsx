import { type ReactNode } from 'react'
import type { AdminPage } from '../../api/admin'
import { ErrorMessage, Pagination, Spinner, Table, type TableColumn } from '../../components'
import type { AsyncState } from '../../hooks/useAsync'

export function DataView<T>({
  state,
  children,
}: {
  state: AsyncState<T>
  children: (data: T) => ReactNode
}) {
  if (state.loading) return <Spinner />
  if (state.error) return <ErrorMessage message={state.error} onRetry={state.reload} />
  return state.data === null ? null : children(state.data)
}

export function AdminList<T extends { id: number }>({
  data,
  page,
  onPage,
  columns,
  caption,
}: {
  data: AdminPage<T>
  page: number
  onPage: (p: number) => void
  columns: TableColumn<T>[]
  caption: string
}) {
  return (
    <>
      <Table
        rows={data.items}
        columns={columns}
        keyOf={(row) => row.id}
        caption={caption}
        emptyTitle={`No ${caption.toLowerCase()} to show`}
      />
      <Pagination page={page + 1} pageCount={data.totalPages} onChange={(p) => onPage(p - 1)} />
    </>
  )
}
