import { Badge } from './Badge'
import { STATUS_TONES, statusLabel, type StatusDomain } from './status'

/**
 * The single place where a glossary status value becomes a colour and a label.
 * Colour is never the only signal: the status text is always rendered.
 */
export function StatusBadge({ domain, value }: { domain: StatusDomain; value: string }) {
  const tone = STATUS_TONES[domain][value] ?? 'muted'
  return <Badge tone={tone}>{statusLabel(value)}</Badge>
}
