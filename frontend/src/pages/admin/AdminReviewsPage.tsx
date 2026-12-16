import { useState } from 'react'
import { adminApi } from '../../api/admin'
import { Button, PageHeader } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { AdminList, DataView } from './AdminList'
import { useAdminAction } from './useAdminAction'

export function AdminReviewsPage() {
  const [page, setPage] = useState(0)
  const state = useAsync(() => adminApi.reviews(page), [page])
  const action = useAdminAction(() => {
    setPage(0)
    state.reload()
  })
  return (
    <>
      <PageHeader title="Published reviews" />
      {action.dialog}
      <DataView state={state}>
        {(data) =>
          data.available ? (
            <AdminList
              data={data.page}
              caption="Published reviews"
              page={page}
              onPage={setPage}
              columns={[
                { key: 'author', header: 'User ID', render: (r) => r.userId },
                { key: 'rating', header: 'Rating', render: (r) => `${r.rating} / 5` },
                { key: 'comment', header: 'Review', render: (r) => r.comment },
                {
                  key: 'delete',
                  header: 'Action',
                  render: (r) => (
                    <Button
                      size="sm"
                      variant="danger"
                      onClick={() =>
                        action.confirm({
                          label: 'Delete review',
                          message: `Remove review ${r.id} from the listing and rating average?`,
                          run: () => adminApi.deleteReview(r.id),
                        })
                      }
                    >
                      Delete review
                    </Button>
                  ),
                },
              ]}
            />
          ) : (
            <p>Review moderation is unavailable until the reviews module is deployed.</p>
          )
        }
      </DataView>
    </>
  )
}
