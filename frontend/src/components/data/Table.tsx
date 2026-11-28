import type { ReactNode } from 'react'
import { EmptyState } from './EmptyState'

export interface TableColumn<T> {
  key: string
  header: string
  render: (row: T) => ReactNode
}

/** Admin data table (users, bookings, reviews). Scrolls sideways on mobile. */
export function Table<T>({
  columns,
  rows,
  keyOf,
  caption,
  emptyTitle = 'Nothing to show',
}: {
  columns: TableColumn<T>[]
  rows: T[]
  keyOf: (row: T) => string | number
  caption?: string
  emptyTitle?: string
}) {
  if (rows.length === 0) {
    return <EmptyState title={emptyTitle} />
  }

  return (
    <div className="table-wrap">
      <table className="table">
        {caption ? <caption className="visually-hidden">{caption}</caption> : null}
        <thead>
          <tr>
            {columns.map((column) => (
              <th key={column.key} scope="col">
                {column.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={keyOf(row)}>
              {columns.map((column) => (
                <td key={column.key}>{column.render(row)}</td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
