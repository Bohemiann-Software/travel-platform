import { useEffect, useState } from 'react'
import { adminApi, type AdminBooking } from '../../api/admin'
import { Button, Input, PageHeader, PriceTag } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { AdminList, DataView } from './AdminList'
import { useAdminAction } from './useAdminAction'

import { bookingColumns } from './booking-columns'

function FailedRefunds() {
  const [page, setPage] = useState(0)
  const state = useAsync(() => adminApi.refunds(page), [page])
  const action = useAdminAction(() => {
    setPage(0)
    state.reload()
  })
  return (
    <section>
      <h2>Failed refunds</h2>
      {action.dialog}
      <DataView state={state}>
        {(data) =>
          data.available ? (
            <AdminList
              data={data.page}
              page={page}
              onPage={setPage}
              caption="Failed refunds"
              columns={[
                { key: 'id', header: 'Payment ID', render: (r) => r.id },
                { key: 'booking', header: 'Booking ID', render: (r) => r.bookingId },
                {
                  key: 'amount',
                  header: 'Amount',
                  render: (r) => <PriceTag amount={r.amount} currency={r.currency} />,
                },
                {
                  key: 'retry',
                  header: 'Action',
                  render: (r) =>
                    data.retryAvailable ? (
                      <Button
                        size="sm"
                        onClick={() =>
                          action.confirm({
                            label: 'Retry refund',
                            message: `Request a refund again for payment ${r.id}?`,
                            run: () => adminApi.retryRefund(r.id),
                          })
                        }
                      >
                        Retry refund
                      </Button>
                    ) : (
                      'Payment service retry unavailable'
                    ),
                },
              ]}
            />
          ) : (
            <p>Refund data is unavailable until the payment module is deployed.</p>
          )
        }
      </DataView>
    </section>
  )
}

export function AdminBookingsPage() {
  const [page, setPage] = useState(0)
  // what is typed in the box, and what is searched for (a moment after typing stops)
  const [typed, setTyped] = useState('')
  const [term, setTerm] = useState('')
  const [typedEmail, setTypedEmail] = useState('')
  const [email, setEmail] = useState('')
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setTerm(typed)
      setEmail(typedEmail)
      setPage(0)
    }, 300)
    return () => window.clearTimeout(timer)
  }, [typed, typedEmail])
  const state = useAsync(() => adminApi.bookings(page, term, email), [page, term, email])
  const action = useAdminAction(state.reload)
  const actions = {
    key: 'actions',
    header: 'Actions',
    render: (b: AdminBooking) => (
      <span className="admin-booking-actions">
        {b.status === 'CONFIRMED' && (
          <Button
            size="sm"
            variant="secondary"
            aria-label={`Mark ${b.bookingNumber} completed`}
            onClick={() =>
              action.confirm({
                label: 'Mark completed',
                message: `Mark ${b.bookingNumber} as completed? The traveller can then review it. This cannot be undone.`,
                run: () => adminApi.completeBooking(b.id),
              })
            }
          >
            Complete
          </Button>
        )}
        {(b.status === 'CONFIRMED' || b.status === 'PENDING_PAYMENT') && (
          <Button
            size="sm"
            variant="danger"
            aria-label={`Cancel ${b.bookingNumber}`}
            onClick={() =>
              action.confirm({
                label: 'Cancel booking',
                message:
                  b.status === 'CONFIRMED'
                    ? `Cancel ${b.bookingNumber}? The payment is refunded in full. This cannot be undone.`
                    : `Cancel ${b.bookingNumber}? It has not been paid. This cannot be undone.`,
                run: () => adminApi.cancelBooking(b.id),
              })
            }
          >
            Cancel
          </Button>
        )}
      </span>
    ),
  }
  return (
    <>
      <PageHeader title="Bookings" />
      <div className="admin-booking-search" role="search">
        <div className="admin-users__search">
          <label htmlFor="admin-booking-search">Search by reference (PRN)</label>
          <Input
            id="admin-booking-search"
            type="search"
            placeholder="PRN-P4S49E"
            value={typed}
            onChange={(event) => setTyped(event.target.value)}
          />
        </div>
        <div className="admin-users__search">
          <label htmlFor="admin-booking-email">Search by email</label>
          <Input
            id="admin-booking-email"
            type="search"
            placeholder="ayse@example.com"
            value={typedEmail}
            onChange={(event) => setTypedEmail(event.target.value)}
          />
        </div>
      </div>
      {action.dialog}
      <DataView state={state}>
        {(data) => (
          <AdminList
            data={data}
            caption={term || email ? 'Bookings found' : 'Bookings'}
            page={page}
            onPage={setPage}
            columns={[...bookingColumns, actions]}
          />
        )}
      </DataView>
      <FailedRefunds />
    </>
  )
}
