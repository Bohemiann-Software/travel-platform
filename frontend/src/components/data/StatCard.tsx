import type { ReactNode } from 'react'

/**
 * One figure with its label and an optional comparison, as the admin overview
 * of the design flow shows them ("Bookings 412, +8% on previous 14 days").
 *
 * The trend is text, never a bare colour or arrow, so it still reads for
 * someone who cannot see the colour.
 */
export function StatCard({
  label,
  value,
  note,
  tone = 'neutral',
}: {
  label: string
  value: ReactNode
  note?: string
  tone?: 'neutral' | 'up' | 'down'
}) {
  return (
    <div className="stat-card">
      <p className="stat-card__label">{label}</p>
      <p className="stat-card__value">{value}</p>
      {note ? <p className={`stat-card__note stat-card__note--${tone}`}>{note}</p> : null}
    </div>
  )
}
