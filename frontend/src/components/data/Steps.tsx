/** Checkout progress indicator: a line of dots with a name and a short note under each. */
export function Steps({
  steps,
  current,
  notes = [],
}: {
  steps: string[]
  current: number
  notes?: string[]
}) {
  return (
    <ol className="steps">
      {steps.map((step, index) => {
        const state = index < current ? 'done' : index === current ? 'current' : 'upcoming'
        const note = state === 'done' ? 'Done' : state === 'current' ? 'Now' : notes[index]
        return (
          <li
            key={step}
            className={`steps__item steps__item--${state}`}
            aria-current={state === 'current' ? 'step' : undefined}
          >
            <span className="steps__label">{step}</span>
            {note ? <span className="steps__note">{note}</span> : null}
          </li>
        )
      })}
    </ol>
  )
}
