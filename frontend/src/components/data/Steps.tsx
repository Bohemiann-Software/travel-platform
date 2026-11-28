/** Checkout progress indicator (review, traveller details, payment, result). */
export function Steps({ steps, current }: { steps: string[]; current: number }) {
  return (
    <ol className="steps">
      {steps.map((step, index) => (
        <li
          key={step}
          className={`steps__item${index === current ? ' steps__item--current' : ''}`}
          aria-current={index === current ? 'step' : undefined}
        >
          <span className="steps__index">{index + 1}</span>
          {step}
        </li>
      ))}
    </ol>
  )
}
