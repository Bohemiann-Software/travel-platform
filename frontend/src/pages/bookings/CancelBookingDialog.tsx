import { useState } from 'react'
import { cancelBooking, type Booking } from '../../api/bookings'
import { ApiError } from '../../api/client'
import { ConfirmDialog, useToast } from '../../components'
import { bookingTitle } from './booking-view'

/**
 * Confirms and cancels a booking that is waiting for payment. `onDone` runs
 * after success and after failure, because a refusal means the booking changed
 * and the page has to read it again.
 */
export function CancelBookingDialog({
  booking,
  onClose,
  onDone,
}: {
  booking: Booking | null
  onClose: () => void
  onDone: () => void
}) {
  const { showToast } = useToast()
  const [cancelling, setCancelling] = useState(false)

  const confirm = async () => {
    if (!booking) return
    setCancelling(true)
    try {
      await cancelBooking(booking.id)
    } catch (cause) {
      showToast(
        cause instanceof ApiError ? cause.message : 'The booking could not be cancelled.',
        'error',
      )
    }
    setCancelling(false)
    onDone()
  }

  return (
    <ConfirmDialog
      open={booking !== null}
      title="Cancel booking?"
      message={
        booking
          ? `${bookingTitle(booking)} (${booking.bookingNumber}) will be cancelled. Nothing has been paid.`
          : ''
      }
      confirmLabel="Cancel booking"
      cancelLabel="Keep my booking"
      loading={cancelling}
      onConfirm={confirm}
      onClose={onClose}
    />
  )
}
