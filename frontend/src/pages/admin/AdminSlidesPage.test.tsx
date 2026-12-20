import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { MemoryRouter } from 'react-router-dom'
import { ToastProvider } from '../../components'
import { AdminSlidesPage } from './AdminSlidesPage'

function json(data: unknown, status = 200) {
  return new Response(JSON.stringify({ success: status < 400, message: 'ok', data }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

const slide = {
  id: 3, badge: 'City break', title: 'Lisbon calling', body: 'Trams and tiles', imageUrl: '/uploads/a.jpg',
  imageAlt: null, ctaLabel: 'See it', ctaLink: '/packages/1', displayOrder: 0, active: true,
}

describe('AdminSlidesPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('lists the slides and adds a new one', async () => {
    const fetchMock = vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
      const url = new URL(String(input))
      if (url.pathname === '/api/v1/admin/slides' && init?.method === 'POST') return Promise.resolve(json({ ...slide, id: 4 }, 201))
      return Promise.resolve(json([slide]))
    })
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <ToastProvider>
          <AdminSlidesPage />
        </ToastProvider>
      </MemoryRouter>,
    )

    expect(await screen.findByText('Lisbon calling')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Add a slide' }))
    await user.type(screen.getByRole('textbox', { name: /^Title/ }), 'Rome')
    await user.type(screen.getByRole('textbox', { name: /^Picture/ }), 'https://x.test/r.jpg')
    await user.click(screen.getByRole('button', { name: 'Save the slide' }))

    await waitFor(() => {
      const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
      expect(post).toBeDefined()
      expect(JSON.parse(String(post?.[1]?.body))).toMatchObject({ title: 'Rome', imageUrl: 'https://x.test/r.jpg', active: true, displayOrder: 1 })
    })
  })
})
