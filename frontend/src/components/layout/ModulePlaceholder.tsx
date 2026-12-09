import { Badge } from '../data/Badge'

/**
 * Temporary body of a route that belongs to a module that is not implemented
 * yet. It names the WBS activity and its owner, so the member who picks the
 * route up knows this file is theirs to replace, and so the demo never shows
 * a blank screen. Delete the placeholder together with the route's real page.
 *
 * `screen` names the picture in `docs/ui/flow/` that this page has to look
 * like. Without it a member has to guess which of the 24 screens is theirs,
 * and the pages drift apart; with it the brief is one file name long.
 */
export function ModulePlaceholder({
  wbs,
  owner,
  title,
  description,
  screen,
  nextSteps = [],
}: {
  wbs: string
  owner: string
  title: string
  description: string
  screen?: string
  nextSteps?: string[]
}) {
  return (
    <section className="placeholder">
      <div className="placeholder__meta">
        <Badge tone="info">{wbs}</Badge>
        <Badge tone="muted">{owner}</Badge>
      </div>
      <h2>{title}</h2>
      <p>{description}</p>
      {screen ? (
        <p className="placeholder__screen">
          Design: <code>docs/ui/flow/{screen}</code>
        </p>
      ) : null}
      {nextSteps.length > 0 ? (
        <ul className="placeholder__list">
          {nextSteps.map((step) => (
            <li key={step}>{step}</li>
          ))}
        </ul>
      ) : null}
    </section>
  )
}
