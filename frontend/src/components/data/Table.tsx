import type { ReactNode } from 'react'
import { EmptyState } from './EmptyState'

export interface TableColumn<T> {
  key: string
  header: string
  render: (row: T) => ReactNode
}

/**
 * Admin data table (users, bookings, reviews).
 *
 * Below 768px each row becomes a card of label and value pairs (UI design
 * v1.0, section 5): a six column table on a phone is unreadable either way,
 * and a horizontal scrollbar hides half the data. The labels come from
 * `data-label`, which the stylesheet shows only on small screens, so there is
 * one markup and no duplicated content for screen readers.
 */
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
                <td key={column.key} data-label={column.header}>
                  {column.render(row)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
