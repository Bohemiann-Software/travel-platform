import type { ReactNode } from 'react'

/** Centres content at max 1200px with the 16px page gutter. */
export function Container({
  size = 'default',
  children,
}: {
  size?: 'default' | 'narrow'
  children: ReactNode
}) {
  return (
    <div className={`container${size === 'narrow' ? ' container--narrow' : ''}`}>{children}</div>
  )
}
