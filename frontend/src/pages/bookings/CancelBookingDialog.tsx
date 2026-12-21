import { useState } from 'react'
import { cancelBooking, previewCancellation, type Booking } from '../../api/bookings'
import { ApiError } from '../../api/client'
import { Button, ConfirmDialog, Modal, useToast } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { bookingTitle } from './booking-view'

const money = (amount: number, currency: string) => `${currency} ${amount.toFixed(2)}`

/**
 * Confirms and cancels a booking. One waiting for payment just ends; a paid one asks the server first what
 * comes back (refund rules live there), so the traveller sees the amount before confirming. `onDone` runs
 * after success and after failure, because a refusal means the booking changed and the page has to read it
 * again.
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
      if (booking.status === 'CONFIRMED') {
        showToast('Booking cancelled. Any refund is sent back to your card.', 'success')
      }
    } catch (cause) {
      showToast(
        cause instanceof ApiError ? cause.message : 'The booking could not be cancelled.',
        'error',
      )
    }
    setCancelling(false)
    onDone()
  }

  if (booking?.status === 'CONFIRMED') {
    return (
      <PaidCancelDialog
        booking={booking}
        cancelling={cancelling}
        onConfirm={confirm}
        onClose={onClose}
      />
    )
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

/** Mounted only while a paid booking is being cancelled, so the preview is read when the dialog opens. */
function PaidCancelDialog({
  booking,
  cancelling,
  onConfirm,
  onClose,
}: {
  booking: Booking
  cancelling: boolean
  onConfirm: () => void
  onClose: () => void
}) {
  const { data: preview, error } = useAsync(() => previewCancellation(booking.id), [booking.id])

  if (preview?.cancellable) {
    const name = `${bookingTitle(booking)} (${booking.bookingNumber}) will be cancelled.`
    let refund = 'You will not get a refund.'
    if (preview.refundAmount >= booking.totalAmount) {
      refund = `${money(preview.refundAmount, preview.currency)} will be refunded to your card.`
    } else if (preview.refundAmount > 0) {
      refund =
        `${money(preview.refundAmount, preview.currency)} of the ` +
        `${money(booking.totalAmount, preview.currency)} you paid will be refunded to your card; ` +
        'the rest is kept under the cancellation terms.'
    }
    return (
      <ConfirmDialog
        open
        title="Cancel booking?"
        message={`${name} ${refund}`}
        confirmLabel="Cancel booking"
        cancelLabel="Keep my booking"
        loading={cancelling}
        onConfirm={onConfirm}
        onClose={onClose}
      />
    )
  }

  let message = 'Checking what you would get back…'
  if (error) {
    message = error
  } else if (preview) {
    message = 'This booking can no longer be cancelled.'
  }
  return (
    <Modal
      open
      title="Cancel booking?"
      onClose={onClose}
      footer={
        <Button variant="secondary" onClick={onClose}>
          Close
        </Button>
      }
    >
      <p>{message}</p>
    </Modal>
  )
}
