import { useState, type FormEvent } from 'react'
import { adminApi, type Activity } from '../../api/admin'
import { ApiError } from '../../api/client'
import {
  Button,
  ErrorMessage,
  FormField,
  Grid,
  Input,
  PageHeader,
  PriceTag,
  Textarea,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { AdminList, DataView } from './AdminList'
import { useAdminAction } from './useAdminAction'

function ActivityForm({
  activity,
  onClose,
  onSaved,
}: {
  activity: Activity | null
  onClose: () => void
  onSaved: () => void
}) {
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const text = (name: string) => String(data.get(name) ?? '').trim()
    const input = {
      name: text('name'),
      city: text('city'),
      durationMinutes: Number(data.get('durationMinutes')),
      price: Number(data.get('price')),
      currency: text('currency'),
      description: text('description') || null,
    }
    setSaving(true)
    setError('')
    try {
      if (activity) await adminApi.editActivity(activity.id, input)
      else await adminApi.createActivity(input)
      onSaved()
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? [
              cause.message,
              ...Object.entries(cause.fieldErrors).map(([field, reason]) => `${field}: ${reason}`),
            ].join(' · ')
          : 'The activity could not be saved.',
      )
    } finally {
      setSaving(false)
    }
  }
  return (
    <form onSubmit={save} className="card card__body">
      <h2>{activity ? 'Edit activity' : 'New activity'}</h2>
      <Grid columns={2}>
        <FormField id="name" label="Name" required>
          <Input id="name" name="name" required defaultValue={activity?.name} />
        </FormField>
        <FormField id="city" label="City" required>
          <Input id="city" name="city" required defaultValue={activity?.city} />
        </FormField>
        <FormField id="durationMinutes" label="Duration (minutes)" required>
          <Input
            id="durationMinutes"
            name="durationMinutes"
            type="number"
            min={15}
            step={1}
            required
            defaultValue={activity?.durationMinutes}
          />
        </FormField>
        <FormField id="price" label="Price" required>
          <Input
            id="price"
            name="price"
            type="number"
            min={0}
            max={99999999.99}
            step="0.01"
            required
            defaultValue={activity?.price}
          />
        </FormField>
        <FormField id="currency" label="Currency" hint="Three uppercase letters, e.g. TRY" required>
          <Input
            id="currency"
            name="currency"
            pattern="[A-Z]{3}"
            maxLength={3}
            required
            defaultValue={activity?.currency}
          />
        </FormField>
        <FormField id="description" label="Description">
          <Textarea
            id="description"
            name="description"
            defaultValue={activity?.description ?? ''}
          />
        </FormField>
      </Grid>
      {error && <ErrorMessage message={error} />}
      <div className="admin-actions">
        <Button type="submit" loading={saving}>
          Save activity
        </Button>
        <Button variant="secondary" onClick={onClose} disabled={saving}>
          Cancel
        </Button>
      </div>
    </form>
  )
}

export function AdminActivitiesPage() {
  const [page, setPage] = useState(0)
  const state = useAsync(() => adminApi.activities(page), [page])
  const [editor, setEditor] = useState<Activity | 'new' | null>(null)
  const action = useAdminAction(state.reload)
  return (
    <>
      <PageHeader
        title="Activity catalog"
        actions={!editor && <Button onClick={() => setEditor('new')}>Add activity</Button>}
      />
      {editor && (
        <ActivityForm
          key={editor === 'new' ? 'new' : editor.id}
          activity={editor === 'new' ? null : editor}
          onClose={() => setEditor(null)}
          onSaved={() => {
            if (editor === 'new') setPage(0)
            setEditor(null)
            state.reload()
          }}
        />
      )}
      {action.dialog}
      <DataView state={state}>
        {(data) => (
          <AdminList
            data={data}
            caption="Activities"
            page={page}
            onPage={setPage}
            columns={[
              { key: 'id', header: 'ID', render: (activity) => activity.id },
              { key: 'name', header: 'Activity', render: (a) => a.name },
              { key: 'city', header: 'City', render: (a) => a.city },
              { key: 'duration', header: 'Duration', render: (a) => `${a.durationMinutes} min` },
              {
                key: 'price',
                header: 'Price',
                render: (a) => <PriceTag amount={a.price} currency={a.currency} />,
              },
              {
                key: 'status',
                header: 'Status',
                render: (a) => (a.active ? 'Active' : 'Inactive'),
              },
              {
                key: 'actions',
                header: 'Actions',
                render: (a) => (
                  <div className="admin-actions">
                    <Button
                      size="sm"
                      variant="secondary"
                      disabled={!!editor}
                      onClick={() => setEditor(a)}
                    >
                      Edit
                    </Button>
                    {a.active && (
                      <Button
                        size="sm"
                        variant="danger"
                        disabled={!!editor}
                        onClick={() =>
                          action.confirm({
                            label: 'Deactivate',
                            message: `Remove ${a.name} from the active catalog?`,
                            run: () => adminApi.deactivateActivity(a.id),
                          })
                        }
                      >
                        Deactivate
                      </Button>
                    )}
                  </div>
                ),
              },
            ]}
          />
        )}
      </DataView>
    </>
  )
}
