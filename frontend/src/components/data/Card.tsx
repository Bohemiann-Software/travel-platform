import type { ReactNode } from 'react'

/**
 * Generic card used by hotel, package and offer results so that every list
 * item on the platform has the same shape.
 */
export function Card({
  media,
  mediaAlt,
  header,
  footer,
  children,
}: {
  /** Image URL from the provider (ER v1.3: main_photo_url / cover_image_url). */
  media?: string | null
  mediaAlt?: string
  header?: ReactNode
  footer?: ReactNode
  children?: ReactNode
}) {
  return (
    <article className="card">
      {media !== undefined ? (
        <div className="card__media">
          {media ? <img src={media} alt={mediaAlt ?? ''} loading="lazy" /> : <span>No photo</span>}
        </div>
      ) : null}
      {header ? <div className="card__header">{header}</div> : null}
      {children ? <div className="card__body">{children}</div> : null}
      {footer ? <div className="card__footer">{footer}</div> : null}
    </article>
  )
}
