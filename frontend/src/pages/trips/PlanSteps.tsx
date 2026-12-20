/** The steps of "flight and hotel": where the traveller is, and what is already done. */
export function PlanSteps({ current }: { current: 'flight' | 'hotel' }) {
  const steps = [
    { id: 'flight', label: 'Choose flight' },
    { id: 'hotel', label: 'Choose hotel' },
    { id: 'trips', label: 'Summary' },
  ]
  const at = current === 'flight' ? 0 : 1
  return (
    <ol className="plan-steps" aria-label="Flight and hotel">
      {steps.map((step, index) => (
        <li
          key={step.id}
          className={`plan-steps__step${index < at ? ' plan-steps__step--done' : ''}${index === at ? ' plan-steps__step--now' : ''}`}
          aria-current={index === at ? 'step' : undefined}
        >
          <span className="plan-steps__dot" aria-hidden="true">
            {index < at ? '✓' : index + 1}
          </span>
          {step.label}
        </li>
      ))}
    </ol>
  )
}
