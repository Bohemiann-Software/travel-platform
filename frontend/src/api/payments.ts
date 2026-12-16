/**
 * Payment endpoints (WBS-7.2).
 */
import { api } from './client'
import type { PaymentStatus } from './types'

export interface PaymentStart {
  paymentId: number
  status: PaymentStatus
  /** The gateway's own page, where the traveller pays. */
  paymentPageUrl: string
}

export function startPayment(bookingId: number): Promise<PaymentStart> {
  return api.post<PaymentStart>(`/bookings/${bookingId}/payments`, undefined, { auth: true })
}
