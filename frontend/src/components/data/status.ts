import type { BadgeTone } from './Badge'

/**
 * Status value to colour tone and label (docs/ui/ui-design_v1.0.md section 2.2).
 * The values themselves come from docs/glossary_v1.2.md section 4 and are never
 * invented in the UI.
 */
export type StatusDomain = 'booking' | 'payment' | 'review'

export const STATUS_TONES: Record<StatusDomain, Record<string, BadgeTone>> = {
  booking: {
    PENDING_PAYMENT: 'warning',
    CONFIRMED: 'success',
    COMPLETED: 'info',
    CANCELLED: 'danger',
    EXPIRED: 'muted',
  },
  payment: {
    PENDING: 'warning',
    SUCCEEDED: 'success',
    FAILED: 'danger',
    REFUND_PENDING: 'warning',
    REFUNDED: 'success',
    REFUND_FAILED: 'danger',
  },
  review: {
    PUBLISHED: 'success',
    DELETED: 'muted',
  },
}

/** `PENDING_PAYMENT` becomes `Pending payment`; the stored value never changes. */
export function statusLabel(value: string): string {
  return value
    .toLowerCase()
    .split('_')
    .map((part, index) => (index === 0 ? part.charAt(0).toUpperCase() + part.slice(1) : part))
    .join(' ')
}
