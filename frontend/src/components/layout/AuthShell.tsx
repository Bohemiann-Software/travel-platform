import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'

/**
 * The two-card screen the design flow uses for signing in and registering
 * (screen 01): one title across the top, then the form the route is about
 * beside a short card for the other route.
 *
 * Both cards are kept on both routes because that is what the flow shows, but
 * only one of them carries a form: two password fields on one screen confuse
 * browsers and password managers, and the other card is one link away.
 */
export function AuthShell({
  title,
  subtitle,
  formTitle,
  children,
  other,
}: {
  title: string
  subtitle: string
  formTitle: string
  children: ReactNode
  other: { title: string; body: string; to: string; label: string; accent?: boolean }
}) {
  return (
    <div className="auth">
      <h1 className="auth__title">{title}</h1>
      <p className="auth__subtitle">{subtitle}</p>

      <div className="auth__cards">
        <section className="auth__card" aria-labelledby="auth-form-title">
          <h2 className="auth__card-title" id="auth-form-title">
            {formTitle}
          </h2>
          {children}
        </section>

        <section className="auth__card auth__card--other" aria-labelledby="auth-other-title">
          <h2 className="auth__card-title" id="auth-other-title">
            {other.title}
          </h2>
          <p>{other.body}</p>
          <Link
            className={`btn ${other.accent ? 'btn--accent' : 'btn--primary'} btn--block`}
            to={other.to}
          >
            {other.label}
          </Link>
        </section>
      </div>
    </div>
  )
}
