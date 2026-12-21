import { todayInIstanbul } from '../home/trip-week'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import {
  Button,
  ConfirmDialog,
  EmptyState,
  ErrorMessage,
  FormField,
  Input,
  PageHeader,
  Skeleton,
  DateInput,
  useToast,
} from '../../components'
import type { TripRequest, TripResponse } from '../../api/trips'
import { createTrip, deleteTrip, getTrips, updateTrip } from '../../api/trips'
import { useAsync } from '../../hooks/useAsync'

function emptyTripRequest(): TripRequest {
  return { title: '', destination: '', startDate: '', endDate: '' }
}

function formatTripDate(value: string): string {
  return new Intl.DateTimeFormat('en-GB', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  }).format(new Date(`${value}T00:00:00Z`))
}

function formatTripRange(trip: TripResponse): string {
  return `${formatTripDate(trip.startDate)} - ${formatTripDate(trip.endDate)}`
}

export function TripsPage() {
  const trips = useAsync(() => getTrips(), [])
  const { showToast } = useToast()
  const [formOpen, setFormOpen] = useState(false)
  const [editingTrip, setEditingTrip] = useState<TripResponse | null>(null)
  const [draft, setDraft] = useState<TripRequest>(emptyTripRequest)
  const [formError, setFormError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const [tripToDelete, setTripToDelete] = useState<TripResponse | null>(null)
  const [deleting, setDeleting] = useState(false)

  const openCreateForm = () => {
    setEditingTrip(null)
    setDraft(emptyTripRequest())
    setFormError(null)
    setFormOpen(true)
  }

  const openEditForm = (trip: TripResponse) => {
    setEditingTrip(trip)
    setDraft({
      title: trip.title,
      destination: trip.destination,
      startDate: trip.startDate,
      endDate: trip.endDate,
    })
    setFormError(null)
    setFormOpen(true)
  }

  const closeForm = () => {
    if (saving) return
    setFormOpen(false)
    setEditingTrip(null)
    setFormError(null)
  }

  const submitTrip = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setFormError(null)
    if (draft.endDate < draft.startDate) {
      setFormError('End date must be on or after start date.')
      return
    }

    setSaving(true)
    try {
      const request = {
        ...draft,
        title: draft.title.trim(),
        destination: draft.destination.trim(),
      }
      if (editingTrip) {
        await updateTrip(editingTrip.id, request)
      } else {
        await createTrip(request)
      }
      showToast(editingTrip ? 'Trip updated.' : 'Trip created.', 'success')
      setFormOpen(false)
      setEditingTrip(null)
      trips.reload()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'Could not save this trip.', 'error')
    } finally {
      setSaving(false)
    }
  }

  const confirmDelete = async () => {
    if (!tripToDelete) return

    setDeleting(true)
    try {
      await deleteTrip(tripToDelete.id)
      showToast('Trip deleted.', 'success')
      setTripToDelete(null)
      trips.reload()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'Could not delete this trip.', 'error')
    } finally {
      setDeleting(false)
    }
  }

  const tripList = trips.data ?? []

  return (
    <>
      <PageHeader
        title="My trips"
        subtitle="Your own day-by-day plans"
        actions={
          <Button variant="accent" onClick={openCreateForm}>
            New trip
          </Button>
        }
      />

      {formOpen ? (
        <section className="card" aria-labelledby="trip-form-heading">
          <div className="card__header">
            <h2 id="trip-form-heading">{editingTrip ? 'Edit trip' : 'Create a trip'}</h2>
          </div>
          <form className="card__body" onSubmit={submitTrip}>
            <div className="search-bar__fields">
              <FormField id="trip-title" label="Trip name" required>
                <Input
                  id="trip-title"
                  value={draft.title}
                  onChange={(event) =>
                    setDraft((current) => ({ ...current, title: event.target.value }))
                  }
                  maxLength={255}
                  required
                />
              </FormField>
              <FormField id="trip-destination" label="Destination" required>
                <Input
                  id="trip-destination"
                  value={draft.destination}
                  onChange={(event) =>
                    setDraft((current) => ({ ...current, destination: event.target.value }))
                  }
                  maxLength={255}
                  required
                />
              </FormField>
              <FormField id="trip-start-date" label="Start date" required>
                <DateInput
                  id="trip-start-date"
                  value={draft.startDate}
                  min={todayInIstanbul()}
                  onChange={(value) =>
                    setDraft((current) => ({ ...current, startDate: value }))
                  }
                  required
                />
              </FormField>
              <FormField id="trip-end-date" label="End date" required>
                <DateInput
                  id="trip-end-date"
                  value={draft.endDate}
                  onChange={(value) =>
                    setDraft((current) => ({ ...current, endDate: value }))
                  }
                  required
                />
              </FormField>
            </div>
            {formError ? (
              <p className="field__error" role="alert">
                {formError}
              </p>
            ) : null}
            <div className="card__footer">
              <Button type="submit" variant="accent" loading={saving}>
                {editingTrip ? 'Save changes' : 'Save trip'}
              </Button>
              <Button variant="secondary" onClick={closeForm} disabled={saving}>
                Cancel
              </Button>
            </div>
          </form>
        </section>
      ) : null}

      <p className="result-meta" role="status" aria-live="polite">
        {trips.loading ? 'Loading trips…' : `${tripList.length} trips`}
      </p>

      {trips.error ? (
        <ErrorMessage message={trips.error} onRetry={trips.reload} />
      ) : trips.loading ? (
        <Skeleton lines={4} height={18} />
      ) : tripList.length > 0 ? (
        <div className="result-list">
          {tripList.map((trip) => (
            <article className="card" aria-label={trip.title} key={trip.id}>
              <div className="card__header">
                <div>
                  <h2>{trip.title}</h2>
                  <p>{trip.destination}</p>
                </div>
              </div>
              <div className="card__body">
                <p>{formatTripRange(trip)}</p>
                <p>{trip.days.length} planned days</p>
              </div>
              <div className="card__footer">
                <Link className="btn btn--accent" to={`/trips/${trip.id}`}>
                  Open {trip.title}
                </Link>
                <Button
                  variant="secondary"
                  aria-label={`Edit ${trip.title}`}
                  onClick={() => openEditForm(trip)}
                >
                  Edit
                </Button>
                <Button
                  variant="danger"
                  aria-label={`Delete ${trip.title}`}
                  onClick={() => setTripToDelete(trip)}
                >
                  Delete
                </Button>
              </div>
            </article>
          ))}
        </div>
      ) : (
        <EmptyState
          title="No trips yet"
          description="Create a trip to start planning your days."
        />
      )}

      <ConfirmDialog
        open={tripToDelete !== null}
        title="Delete trip?"
        message={`Delete ${tripToDelete?.title ?? 'this trip'} and its itinerary? This cannot be undone.`}
        confirmLabel="Delete trip"
        loading={deleting}
        onConfirm={() => void confirmDelete()}
        onClose={() => {
          if (!deleting) setTripToDelete(null)
        }}
      />
    </>
  )
}
