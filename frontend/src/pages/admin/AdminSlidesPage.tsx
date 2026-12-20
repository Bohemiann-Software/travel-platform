import { useState, type FormEvent } from 'react'
import {
  createSlide,
  deleteSlide,
  getAllSlides,
  updateSlide,
  type LandingSlideData,
  type LandingSlideInput,
} from '../../api/landing'
import { Button, EmptyState, ErrorMessage, FormField, Input, PageHeader, Skeleton, Textarea, useToast } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { assetUrl } from '../../lib/assets'
import { PictureUpload } from './PictureUpload'

const EMPTY: LandingSlideInput = {
  badge: '',
  title: '',
  body: '',
  imageUrl: '',
  imageAlt: '',
  ctaLabel: 'Log in to start',
  ctaLink: '/login',
  displayOrder: 0,
  active: true,
}

function toInput(slide: LandingSlideData): LandingSlideInput {
  const { id: _id, ...rest } = slide
  void _id
  return rest
}

/** The slides at the top of the opening page: the picture, the words and the button of each, and their order. */
export function AdminSlidesPage() {
  const { showToast } = useToast()
  const [reloads, setReloads] = useState(0)
  const slides = useAsync(getAllSlides, [reloads])
  const [editing, setEditing] = useState<{ id: number | null; value: LandingSlideInput } | null>(null)
  const [saving, setSaving] = useState(false)

  const reload = () => setReloads((count) => count + 1)
  const list = slides.data ?? []

  const save = async (event: FormEvent) => {
    event.preventDefault()
    if (!editing) return
    setSaving(true)
    try {
      const value = { ...editing.value, displayOrder: editing.id === null ? list.length : editing.value.displayOrder }
      if (editing.id === null) await createSlide(value)
      else await updateSlide(editing.id, value)
      showToast('The slide is saved.', 'success')
      setEditing(null)
      reload()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'The slide could not be saved.', 'error')
    } finally {
      setSaving(false)
    }
  }

  const move = async (slide: LandingSlideData, by: -1 | 1) => {
    const at = list.findIndex((item) => item.id === slide.id)
    const other = list[at + by]
    if (!other) return
    try {
      // the two swap their places in the order
      await Promise.all([
        updateSlide(slide.id, { ...toInput(slide), displayOrder: other.displayOrder === slide.displayOrder ? other.displayOrder + by : other.displayOrder }),
        updateSlide(other.id, { ...toInput(other), displayOrder: slide.displayOrder }),
      ])
      reload()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'The order could not be changed.', 'error')
    }
  }

  const toggle = async (slide: LandingSlideData) => {
    try {
      await updateSlide(slide.id, { ...toInput(slide), active: !slide.active })
      reload()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'The slide could not be changed.', 'error')
    }
  }

  const remove = async (slide: LandingSlideData) => {
    if (!window.confirm(`Delete the slide “${slide.title}”?`)) return
    try {
      await deleteSlide(slide.id)
      reload()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'The slide could not be deleted.', 'error')
    }
  }

  return (
    <>
      <PageHeader
        title="Slides"
        subtitle="The big slides on top of the opening page. Without an active slide the page shows its default ones."
      />
      {editing ? (
        <form className="card card__body admin-slide-form" onSubmit={save}>
          <h2>{editing.id === null ? 'New slide' : 'Change the slide'}</h2>
          <FormField id="slide-title" label="Title" required>
            <Input
              id="slide-title"
              required
              maxLength={160}
              value={editing.value.title}
              onChange={(event) => setEditing({ ...editing, value: { ...editing.value, title: event.target.value } })}
            />
          </FormField>
          <FormField id="slide-badge" label="Small label above the title" hint="Optional, for example “City break”.">
            <Input
              id="slide-badge"
              maxLength={60}
              value={editing.value.badge ?? ''}
              onChange={(event) => setEditing({ ...editing, value: { ...editing.value, badge: event.target.value } })}
            />
          </FormField>
          <FormField id="slide-text" label="Text">
            <Textarea
              id="slide-text"
              rows={3}
              maxLength={600}
              value={editing.value.body ?? ''}
              onChange={(event) => setEditing({ ...editing, value: { ...editing.value, body: event.target.value } })}
            />
          </FormField>
          <FormField id="slide-image" label="Picture" required hint="Upload one, or paste an address (https://…).">
            <Input
              id="slide-image"
              required
              value={editing.value.imageUrl}
              onChange={(event) => setEditing({ ...editing, value: { ...editing.value, imageUrl: event.target.value } })}
            />
          </FormField>
          <div className="admin-actions">
            <PictureUpload onUploaded={(url) => setEditing((current) => (current ? { ...current, value: { ...current.value, imageUrl: url } } : current))} />
          </div>
          {editing.value.imageUrl ? (
            <img className="admin-slide-form__preview" src={assetUrl(editing.value.imageUrl)} alt="Preview of the slide" />
          ) : null}
          <FormField id="slide-alt" label="What the picture shows" hint="For people who cannot see it.">
            <Input
              id="slide-alt"
              maxLength={200}
              value={editing.value.imageAlt ?? ''}
              onChange={(event) => setEditing({ ...editing, value: { ...editing.value, imageAlt: event.target.value } })}
            />
          </FormField>
          <FormField id="slide-cta" label="Button text">
            <Input
              id="slide-cta"
              maxLength={60}
              value={editing.value.ctaLabel ?? ''}
              onChange={(event) => setEditing({ ...editing, value: { ...editing.value, ctaLabel: event.target.value } })}
            />
          </FormField>
          <FormField id="slide-link" label="Button goes to" hint="A page of the site such as /login or /packages/3, or an address (https://…).">
            <Input
              id="slide-link"
              maxLength={300}
              value={editing.value.ctaLink ?? ''}
              onChange={(event) => setEditing({ ...editing, value: { ...editing.value, ctaLink: event.target.value } })}
            />
          </FormField>
          <label className="admin-check">
            <input
              type="checkbox"
              checked={editing.value.active}
              onChange={(event) => setEditing({ ...editing, value: { ...editing.value, active: event.target.checked } })}
            />
            Show this slide
          </label>
          <div className="admin-actions">
            <Button type="submit" loading={saving}>
              Save the slide
            </Button>
            <Button variant="secondary" onClick={() => setEditing(null)}>
              Cancel
            </Button>
          </div>
        </form>
      ) : (
        <p>
          <Button onClick={() => setEditing({ id: null, value: { ...EMPTY } })}>Add a slide</Button>
        </p>
      )}

      {slides.loading ? <Skeleton /> : null}
      {slides.error ? <ErrorMessage message={slides.error} onRetry={reload} /> : null}
      {!slides.loading && !slides.error && list.length === 0 ? (
        <EmptyState title="No slides yet" description="The opening page shows its default slides until you add one." />
      ) : null}
      <ul className="admin-slides">
        {list.map((slide, index) => (
          <li key={slide.id} className={`admin-slide${slide.active ? '' : ' admin-slide--off'}`}>
            <img src={assetUrl(slide.imageUrl)} alt="" />
            <div>
              <strong>{slide.title}</strong>
              <p>{slide.body}</p>
              <small>{slide.active ? 'Shown' : 'Hidden'}</small>
            </div>
            <div className="admin-actions">
              <Button variant="ghost" size="sm" aria-label={`Move ${slide.title} up`} disabled={index === 0} onClick={() => void move(slide, -1)}>
                ↑
              </Button>
              <Button variant="ghost" size="sm" aria-label={`Move ${slide.title} down`} disabled={index === list.length - 1} onClick={() => void move(slide, 1)}>
                ↓
              </Button>
              <Button variant="secondary" size="sm" onClick={() => setEditing({ id: slide.id, value: toInput(slide) })}>
                Edit
              </Button>
              <Button variant="secondary" size="sm" onClick={() => void toggle(slide)}>
                {slide.active ? 'Hide' : 'Show'}
              </Button>
              <Button variant="ghost" size="sm" onClick={() => void remove(slide)}>
                Delete
              </Button>
            </div>
          </li>
        ))}
      </ul>
    </>
  )
}
