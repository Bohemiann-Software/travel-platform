import { useId } from 'react'

/** The Shahrud suitcase. The S is cut out, so the surface behind the mark shows through it. */
export function BrandMark({ className }: { className?: string }) {
  const slot = useId()
  return (
    <svg className={className} viewBox="62 60 896 918" aria-hidden="true" focusable="false">
      <mask id={slot} maskUnits="userSpaceOnUse" x="0" y="0" width="1020" height="1040">
        <rect width="1020" height="1040" fill="#fff" />
        <path d="M1000 446.5H444a93 93 0 0 0 0 186.5h132a93 93 0 0 1 0 186H20" fill="none" stroke="#000" strokeWidth="88" />
      </mask>
      <path
        d="M342 270V185c0-55 28-83 83-83h170c55 0 83 28 83 83v85"
        fill="none"
        stroke="var(--brand-handle, var(--color-yellow))"
        strokeWidth="84"
      />
      <rect x="62" y="250" width="896" height="728" rx="176" fill="var(--color-coral)" mask={`url(#${slot})`} />
    </svg>
  )
}
