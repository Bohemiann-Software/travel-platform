import { useState } from 'react'
import { adminApi } from '../../api/admin'
import { Button, PageHeader, PriceTag } from '../../components'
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
  const state = useAsync(() => adminApi.bookings(page), [page])
  return (
    <>
      <PageHeader title="Bookings" />
      <DataView state={state}>
        {(data) => (
          <AdminList
            data={data}
            caption="Bookings"
            page={page}
            onPage={setPage}
            columns={bookingColumns}
          />
        )}
      </DataView>
      <FailedRefunds />
    </>
  )
}
