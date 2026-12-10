/** Read-only star row for hotel stars or a rating value. */
export function Stars({ value, max = 5, label }: { value: number; max?: number; label?: string }) {
  const filled = Math.round(Math.max(0, Math.min(value, max)))
  const text = label ?? `${filled} out of ${max}`
  return (
    <span className="stars" title={text}>
      <span aria-hidden="true">{'★'.repeat(filled) + '☆'.repeat(max - filled)}</span>
      <span className="visually-hidden">{text}</span>
    </span>
  )
}
