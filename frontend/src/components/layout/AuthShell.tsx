import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

/**
 * Centered single-card layout for signing in and registering, with a link at
 * the bottom of the card to switch to the other route.
 */
export function AuthShell({
  title,
  subtitle,
  children,
  switchLink,
}: {
  title: string
  subtitle: string
  children: ReactNode
  switchLink?: { prompt: string; to: string; label: string }
}) {
  return (
    <div className="auth">
      <h1 className="auth__title" id="auth-title">
        {title}
      </h1>
      <p className="auth__subtitle">{subtitle}</p>

      <section className="auth__card" aria-labelledby="auth-title">
        {children}
        {switchLink ? (
          <p className="auth__switch">
            {switchLink.prompt} <Link to={switchLink.to}>{switchLink.label}</Link>
          </p>
        ) : null}
      </section>
    </div>
  )
}
