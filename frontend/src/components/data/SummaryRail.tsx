import type { ReactNode } from 'react'

/**
 * The box on the right of the booking screens of the design flow: what is
 * being booked, the lines that make up the price, the total, a note and the
 * action. Checkout (WBS-6.2), the hotel detail and the package detail all show
 * the same box, so it lives here rather than in one page.
 */
export function SummaryRail({
  title,
  children,
  totalLabel = 'Total',
  totalValue,
  note,
  action,
}: {
  title: string
  children?: ReactNode
  totalLabel?: string
  totalValue?: ReactNode
  note?: ReactNode
  action?: ReactNode
}) {
  return (
    <aside className="booking-rail" aria-label={title}>
      <h2 className="booking-rail__title">{title}</h2>
      {children}
      {totalValue !== undefined ? (
        <p className="booking-rail__total">
          <span>{totalLabel}</span>
          <span>{totalValue}</span>
        </p>
      ) : null}
      {note ? <div className="booking-rail__note">{note}</div> : null}
      {action}
    </aside>
  )
}
