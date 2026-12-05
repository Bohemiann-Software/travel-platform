/**
 * First focusable element of every page: lets a keyboard or screen reader user
 * jump straight to the content instead of tabbing through the whole navigation
 * on each page (UI design v1.0, principle 6). It is invisible until focused.
 */
export function SkipLink({ targetId = 'main' }: { targetId?: string }) {
  return (
    <a className="skip-link" href={`#${targetId}`}>
      Skip to content
    </a>
  )
}
