import { lazy, Suspense } from 'react'
import { adminApi } from '../../api/admin'
import { Grid, PageHeader, Spinner, PriceTag, StatCard, Table } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { bookingColumns } from './booking-columns'
import { DataView } from './AdminList'

const BarChart = lazy(() => import('./BarChart'))

export function AdminDashboardPage() {
  const stats = useAsync(adminApi.statistics)
  const latest = useAsync(() => adminApi.bookings(0))
  return (
    <div className="admin-overview">
      <PageHeader title="Overview" />
      <DataView state={stats}>
        {(s) => (
          <>
            <Grid>
              <StatCard label="Registered users" value={s.users} />
              <StatCard label="Bookings" value={s.bookings} />
              <StatCard label="Cancelled bookings" value={s.cancellations} />
            </Grid>
            <Suspense fallback={<Spinner />}>
              <BarChart
                title="Registrations and bookings · last 14 days"
                labels={s.days.map((day) => day.date)}
                series={[
                  {
                    label: 'Registrations',
                    data: s.days.map((day) => day.users),
                    backgroundColor: '#1b6857',
                  },
                  {
                    label: 'Bookings',
                    data: s.days.map((day) => day.bookings),
                    backgroundColor: '#345d98',
                  },
                ]}
              />
            </Suspense>
            <section>
              <h2>Net receipts</h2>
              {!s.paymentsAvailable ? (
                <p>Revenue data is unavailable until the payment module is deployed.</p>
              ) : s.revenue.length === 0 ? (
                <StatCard label="Revenue received" value="0" />
              ) : (
                <Grid columns={2}>
                  {s.revenue.map((r) => (
                    <div key={r.currency}>
                      <StatCard
                        label={`Payments retained · ${r.currency}`}
                        value={<PriceTag amount={r.amount} currency={r.currency} />}
                      />
                      <Suspense fallback={<Spinner />}>
                        <BarChart
                          title={`Revenue in ${r.currency}`}
                          labels={['All time']}
                          series={[
                            { label: r.currency, data: [r.amount], backgroundColor: '#1b6857' },
                          ]}
                        />
                      </Suspense>
                    </div>
                  ))}
                </Grid>
              )}
            </section>
          </>
        )}
      </DataView>
      <section>
        <h2>Latest bookings</h2>
        <DataView state={latest}>
          {(data) => (
            <Table
              caption="Latest bookings"
              rows={data.items.slice(0, 5)}
              columns={bookingColumns}
              keyOf={(b) => b.id}
              emptyTitle="No bookings yet"
            />
          )}
        </DataView>
      </section>
    </div>
  )
}
