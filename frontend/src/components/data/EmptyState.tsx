import type { ReactNode } from 'react'

/** Shown instead of an empty list, always with a way forward. */
export function EmptyState({
  title,
  description,
  action,
}: {
  title: string
  description?: string
  action?: ReactNode
}) {
  return (
    <div className="state-block">
      <p className="state-block__title">{title}</p>
      {description ? <p>{description}</p> : null}
      {action}
    </div>
  )
}
