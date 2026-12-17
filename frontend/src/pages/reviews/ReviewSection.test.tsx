import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../../auth/AuthProvider'
import { ToastProvider } from '../../components'
import { ReviewSection } from './ReviewSection'
import type { Review, ReviewEligibility, ReviewPage } from '../../api/reviews'

function review(overrides: Partial<Review> = {}): Review {
  return {
    id: 1,
    rating: 4,
    comment: 'Lovely stay, quiet rooms.',
    authorName: 'Elif K.',
    hotelId: 42,
    packageId: null,
    status: 'PUBLISHED',
    createdAt: '2026-12-01T10:00:00',
    ...overrides,
  }
}

function page(overrides: Partial<ReviewPage> = {}): ReviewPage {
  return {
    content: [review()],
    page: 0,
    size: 5,
    totalElements: 1,
    totalPages: 1,
    rating: { average: 4, count: 1 },
    ...overrides,
  }
}

const eligible: ReviewEligibility = { eligible: true, bookingId: 9, reason: null }

function envelope(body: unknown, status = 200, message = 'Success'): Response {
  return new Response(JSON.stringify({ success: status < 400, message, data: body }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

type Routes = {
  list?: () => Response
  eligibility?: () => Response
  create?: () => Response
  update?: () => Response
  remove?: () => Response
}

/** Answers each endpoint of the reviews API; everything else is a test error. */
function stubApi(routes: Routes) {
  const fetchMock = vi.fn((input: string | URL | Request, init?: RequestInit) => {
    const url = new URL(String(input))
    const method = init?.method ?? 'GET'
    // the auth provider confirms the stored session with the backend
    if (url.pathname.endsWith('/auth/me')) {
      const stored = window.localStorage.getItem('travel-platform.user')
      return Promise.resolve(stored ? envelope(JSON.parse(stored)) : envelope(null, 401, 'Unauthorized'))
    }
    if (url.pathname.endsWith('/reviews/eligibility')) return Promise.resolve(routes.eligibility?.() ?? envelope(eligible))
    if (url.pathname.endsWith('/reviews') && method === 'GET') return Promise.resolve(routes.list?.() ?? envelope(page()))
    if (url.pathname.endsWith('/reviews') && method === 'POST') return Promise.resolve(routes.create?.() ?? envelope(review(), 201))
    if (/\/reviews\/\d+$/.test(url.pathname) && method === 'PUT') return Promise.resolve(routes.update?.() ?? envelope(review({ rating: 5 })))
    if (/\/reviews\/\d+$/.test(url.pathname) && method === 'DELETE') return Promise.resolve(routes.remove?.() ?? envelope(review({ status: 'DELETED' })))
    return Promise.reject(new Error(`unexpected request ${method} ${url.pathname}`))
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function callsTo(fetchMock: ReturnType<typeof stubApi>, method: string, suffix: string) {
  return fetchMock.mock.calls.filter(
    (call) => (call[1]?.method ?? 'GET') === method && new URL(String(call[0])).pathname.endsWith(suffix),
  )
}

function signIn(roles: string[] = ['ROLE_USER']) {
  window.localStorage.setItem('travel-platform.token', 'token')
  window.localStorage.setItem(
    'travel-platform.user',
    JSON.stringify({ id: 1, email: 'a@example.com', firstName: 'Ada', lastName: 'Lovelace', roles }),
  )
}

function renderSection(props: Partial<React.ComponentProps<typeof ReviewSection>> = {}) {
  return render(
    <MemoryRouter>
      <AuthProvider>
        <ToastProvider>
          <ReviewSection hotelId={42} {...props} />
        </ToastProvider>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('ReviewSection', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('shows our average, the count and the reviews, and keeps the provider score apart', async () => {
    stubApi({ list: () => envelope(page({ rating: { average: 4.5, count: 2 } })) })

    renderSection({ providerRating: 9.1 })

    expect(await screen.findByText('Lovely stay, quiet rooms.')).toBeInTheDocument()
    expect(screen.getByLabelText('Average rating')).toHaveTextContent('4.5')
    expect(screen.getByText(/2 reviews from completed bookings/)).toBeInTheDocument()
    expect(screen.getByText(/provider's own score is 9\.1 and is a different number/)).toBeInTheDocument()
    expect(screen.getByText('Elif K.')).toBeInTheDocument()
  })

  it('asks the backend for the reviews of this hotel without a login', async () => {
    const fetchMock = stubApi({})

    renderSection()
    await screen.findByText('Lovely stay, quiet rooms.')

    const url = new URL(String(callsTo(fetchMock, 'GET', '/reviews')[0][0]))
    expect(url.searchParams.get('hotelId')).toBe('42')
    expect(url.searchParams.get('size')).toBe('5')
    expect(callsTo(fetchMock, 'GET', '/reviews/eligibility')).toHaveLength(0)
  })

  it('says so when there are no reviews yet', async () => {
    stubApi({ list: () => envelope(page({ content: [], totalElements: 0, rating: { average: null, count: 0 } })) })

    renderSection()

    expect(await screen.findByText('No reviews yet.')).toBeInTheDocument()
    expect(screen.getByLabelText('Average rating')).toHaveTextContent('—')
  })

  it('requests nothing for a hotel that is not stored locally', async () => {
    const fetchMock = stubApi({})

    renderSection({ hotelId: null, ourRating: { average: null, count: 0 } })

    expect(await screen.findByText(/has no booking with us yet/)).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('invites a guest to log in instead of showing the form', async () => {
    stubApi({})

    renderSection()

    expect(await screen.findByRole('link', { name: 'Log in' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Write a review' })).not.toBeInTheDocument()
  })

  it('explains why a traveller without a completed booking cannot review', async () => {
    signIn()
    stubApi({ eligibility: () => envelope({ eligible: false, bookingId: null, reason: 'NO_COMPLETED_BOOKING' }) })

    renderSection()

    expect(await screen.findByText(/after a booking of yours for it is completed/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Write a review' })).not.toBeInTheDocument()
  })

  it('tells a traveller who already reviewed that they have', async () => {
    signIn()
    stubApi({ eligibility: () => envelope({ eligible: false, bookingId: null, reason: 'ALREADY_REVIEWED' }) })

    renderSection()

    expect(await screen.findByText(/You have already reviewed this hotel/)).toBeInTheDocument()
  })

  it('lets an eligible traveller write a review for the booking the backend named', async () => {
    signIn()
    const fetchMock = stubApi({})
    const user = userEvent.setup()

    renderSection()
    await user.click(await screen.findByRole('button', { name: 'Write a review' }))
    await user.click(screen.getByRole('button', { name: '5 out of 5' }))
    await user.type(screen.getByLabelText(/Comment/), '  Great breakfast  ')
    await user.click(screen.getByRole('button', { name: 'Publish review' }))

    await waitFor(() => expect(callsTo(fetchMock, 'POST', '/reviews')).toHaveLength(1))
    const call = callsTo(fetchMock, 'POST', '/reviews')[0]
    expect(JSON.parse(String(call[1]?.body))).toEqual({ bookingId: 9, rating: 5, comment: 'Great breakfast' })
    // the list and the eligibility are read again
    await waitFor(() => expect(callsTo(fetchMock, 'GET', '/reviews').length).toBeGreaterThan(1))
    expect(callsTo(fetchMock, 'GET', '/reviews/eligibility').length).toBeGreaterThan(1)
    expect(await screen.findByText('Thank you, your review is published.')).toBeInTheDocument()
  })

  it('lets the author edit their own review: the form holds it, and the change is sent to that review', async () => {
    signIn()
    const mineReview = review({ id: 77, rating: 2, comment: 'Noisy at night.' })
    const fetchMock = stubApi({
      eligibility: () =>
        envelope({ eligible: false, bookingId: null, reason: 'ALREADY_REVIEWED', myReview: mineReview }),
    })
    const user = userEvent.setup()

    renderSection()
    expect(await screen.findByText(/You have already reviewed this hotel/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Edit my review' }))

    expect(screen.getByRole('heading', { name: 'Edit your review' })).toBeInTheDocument()
    const comment = screen.getByLabelText(/Comment/)
    expect(comment).toHaveValue('Noisy at night.')
    expect(screen.getByRole('button', { name: '2 out of 5' })).toHaveAttribute('aria-pressed', 'true')

    await user.click(screen.getByRole('button', { name: '4 out of 5' }))
    await user.clear(comment)
    await user.type(comment, '  Quieter on the second night  ')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    await waitFor(() => expect(callsTo(fetchMock, 'PUT', '/reviews/77')).toHaveLength(1))
    expect(JSON.parse(String(callsTo(fetchMock, 'PUT', '/reviews/77')[0][1]?.body))).toEqual({
      rating: 4,
      comment: 'Quieter on the second night',
    })
    expect(callsTo(fetchMock, 'POST', '/reviews')).toHaveLength(0)
    expect(await screen.findByText('Your review was updated.')).toBeInTheDocument()
    await waitFor(() => expect(callsTo(fetchMock, 'GET', '/reviews').length).toBeGreaterThan(1))
  })

  it('offers no edit when the traveller has no review of their own to change', async () => {
    signIn()
    stubApi({ eligibility: () => envelope({ eligible: false, bookingId: null, reason: 'ALREADY_REVIEWED' }) })

    renderSection()

    expect(await screen.findByText(/You have already reviewed this hotel/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Edit my review' })).not.toBeInTheDocument()
  })

  it('shows the backend message when the edit is refused and keeps the form open', async () => {
    signIn()
    stubApi({
      eligibility: () =>
        envelope({ eligible: false, bookingId: null, reason: 'ALREADY_REVIEWED', myReview: review({ id: 77 }) }),
      update: () => envelope(null, 409, 'A deleted review cannot be edited'),
    })
    const user = userEvent.setup()

    renderSection()
    await user.click(await screen.findByRole('button', { name: 'Edit my review' }))
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('A deleted review cannot be edited')
    expect(screen.getByRole('button', { name: 'Save changes' })).toBeInTheDocument()
  })

  it('asks for a rating and a comment before sending anything', async () => {
    signIn()
    const fetchMock = stubApi({})
    const user = userEvent.setup()

    renderSection()
    await user.click(await screen.findByRole('button', { name: 'Write a review' }))
    await user.click(screen.getByRole('button', { name: 'Publish review' }))
    expect(await screen.findByText('Choose a rating from 1 to 5 stars.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: '3 out of 5' }))
    await user.click(screen.getByRole('button', { name: 'Publish review' }))
    expect(await screen.findByText('Write a few words about your stay.')).toBeInTheDocument()
    expect(callsTo(fetchMock, 'POST', '/reviews')).toHaveLength(0)
  })

  it('shows the backend message when a rule refuses the review', async () => {
    signIn()
    stubApi({ create: () => envelope(null, 409, 'You have already reviewed this hotel') })
    const user = userEvent.setup()

    renderSection()
    await user.click(await screen.findByRole('button', { name: 'Write a review' }))
    await user.click(screen.getByRole('button', { name: '4 out of 5' }))
    await user.type(screen.getByLabelText(/Comment/), 'Nice')
    await user.click(screen.getByRole('button', { name: 'Publish review' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('You have already reviewed this hotel')
  })

  it('shows the delete button only to an administrator', async () => {
    signIn(['ROLE_USER'])
    stubApi({})

    renderSection()
    await screen.findByText('Lovely stay, quiet rooms.')

    expect(screen.queryByRole('button', { name: 'Delete review' })).not.toBeInTheDocument()
  })

  it('lets an administrator delete a review after confirming, then reloads the list (FR-40)', async () => {
    signIn(['ROLE_ADMIN'])
    const fetchMock = stubApi({})
    const user = userEvent.setup()

    renderSection()
    await user.click(await screen.findByRole('button', { name: 'Delete review' }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText(/cannot write another review/)).toBeInTheDocument()
    expect(callsTo(fetchMock, 'DELETE', '/reviews/1')).toHaveLength(0)

    await user.click(within(dialog).getByRole('button', { name: 'Delete review' }))

    await waitFor(() => expect(callsTo(fetchMock, 'DELETE', '/reviews/1')).toHaveLength(1))
    await waitFor(() => expect(callsTo(fetchMock, 'GET', '/reviews').length).toBeGreaterThan(1))
  })

  it('pages through the reviews', async () => {
    const fetchMock = stubApi({ list: () => envelope(page({ totalElements: 12, totalPages: 3 })) })
    const user = userEvent.setup()

    renderSection()
    await screen.findByText('Lovely stay, quiet rooms.')

    await user.click(screen.getByRole('button', { name: /next|2/i }))

    await waitFor(() => expect(callsTo(fetchMock, 'GET', '/reviews')).toHaveLength(2))
    expect(new URL(String(callsTo(fetchMock, 'GET', '/reviews')[1][0])).searchParams.get('page')).toBe('1')
  })

  it('offers a retry when the reviews cannot be loaded', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    renderSection()

    expect(await screen.findByText(/could not be reached/i)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})
