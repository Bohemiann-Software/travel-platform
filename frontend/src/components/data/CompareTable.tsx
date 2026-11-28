import type { ReactNode } from 'react'

/**
 * Side-by-side comparison of the selected offers (FR-09 flights, FR-14 hotels).
 */
export function CompareTable<T>({
  items,
  fields,
  caption = 'Comparison of selected offers',
}: {
  items: T[]
  fields: { label: string; render: (item: T) => ReactNode }[]
  caption?: string
}) {
  return (
    <div className="table-wrap">
      <table className="table">
        <caption className="visually-hidden">{caption}</caption>
        <thead>
          <tr>
            <th scope="col">Field</th>
            {items.map((_item, index) => (
              <th key={index} scope="col">
                Option {index + 1}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {fields.map((field) => (
            <tr key={field.label}>
              <th scope="row">{field.label}</th>
              {items.map((item, index) => (
                <td key={index}>{field.render(item)}</td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
