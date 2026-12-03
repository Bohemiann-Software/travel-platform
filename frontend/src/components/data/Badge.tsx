import type { ReactNode } from 'react'

export type BadgeTone = 'neutral' | 'success' | 'warning' | 'danger' | 'info' | 'muted'

/** Small label for amenities, board types, item types. */
export function Badge({ tone = 'neutral', children }: { tone?: BadgeTone; children: ReactNode }) {
  const toneClass = tone === 'neutral' ? '' : ` badge--${tone}`
  return <span className={`badge${toneClass}`}>{children}</span>
}
