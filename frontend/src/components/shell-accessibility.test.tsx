import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { useState } from 'react'
import { beforeEach, describe, expect, it } from 'vitest'
import { AppLayout } from './layout/AppLayout'
import { SearchLayout } from './layout/SearchLayout'
import { Modal } from './data/Modal'
import { Table } from './data/Table'
import { Tabs } from './data/Tabs'
import { AuthProvider } from '../auth/AuthProvider'

/**
 * The responsive and keyboard promises of docs/ui/ui-design_v1.0.md, section 5
 * and principle 6. They are easy to break later by accident, so each one has a
 * test rather than a note in a document.
 */
function withRouter(ui: React.ReactNode, path = '/') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>{ui}</AuthProvider>
    </MemoryRouter>,
  )
}

describe('app shell accessibility', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  it('starts every page with a skip link that targets the main content', () => {
    withRouter(
      <Routes>
        <Route element={<AppLayout />}>
          <Route path="/" element={<p>page body</p>} />
        </Route>
      </Routes>,
    )

    const link = screen.getByRole('link', { name: 'Skip to content' })
    expect(link).toHaveAttribute('href', '#main')
    expect(screen.getByRole('main')).toHaveAttribute('id', 'main')
    // it is the first thing a keyboard user reaches
    expect(document.body.querySelector('a')).toBe(link)
  })

  it('collapses the navigation behind a menu button that reports its state', async () => {
    const user = userEvent.setup()
    withRouter(
      <Routes>
        <Route element={<AppLayout />}>
          <Route path="/" element={<p>page body</p>} />
        </Route>
      </Routes>,
    )

    const toggle = screen.getByRole('button', { name: /Open menu/ })
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
    expect(toggle).toHaveAttribute('aria-controls')

    await user.click(toggle)
    expect(screen.getByRole('button', { name: /Close menu/ })).toHaveAttribute(
      'aria-expanded',
      'true',
    )

    await user.keyboard('{Escape}')
    await waitFor(() =>
      expect(screen.getByRole('button', { name: /Open menu/ })).toHaveAttribute(
        'aria-expanded',
        'false',
      ),
    )
  })
})

describe('SearchLayout filter drawer', () => {
  it('puts the filters behind a button and closes again from inside', async () => {
    const user = userEvent.setup()
    render(
      <SearchLayout filters={<p>filter panel</p>}>
        <p>results</p>
      </SearchLayout>,
    )

    const toggle = screen.getByRole('button', { name: 'Filters' })
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
    expect(screen.getByText('filter panel')).toBeInTheDocument()

    await user.click(toggle)
    expect(toggle).toHaveAttribute('aria-expanded', 'true')

    await user.click(screen.getByRole('button', { name: 'Show results' }))
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
  })

  it('closes the drawer with Escape', async () => {
    const user = userEvent.setup()
    render(
      <SearchLayout filters={<p>filter panel</p>}>
        <p>results</p>
      </SearchLayout>,
    )

    const toggle = screen.getByRole('button', { name: 'Filters' })
    await user.click(toggle)
    expect(toggle).toHaveAttribute('aria-expanded', 'true')

    await user.keyboard('{Escape}')
    await waitFor(() => expect(toggle).toHaveAttribute('aria-expanded', 'false'))
  })
})

describe('Tabs keyboard pattern', () => {
  function TabsHarness() {
    const [active, setActive] = useState('rooms')
    return (
      <Tabs
        items={[
          { id: 'rooms', label: 'Rooms' },
          { id: 'amenities', label: 'Amenities' },
          { id: 'reviews', label: 'Reviews' },
        ]}
        active={active}
        onChange={setActive}
      />
    )
  }

  it('keeps only the selected tab in the tab order', () => {
    render(<TabsHarness />)

    expect(screen.getByRole('tab', { name: 'Rooms' })).toHaveAttribute('tabindex', '0')
    expect(screen.getByRole('tab', { name: 'Amenities' })).toHaveAttribute('tabindex', '-1')
  })

  it('moves between tabs with the arrow keys, Home and End', async () => {
    const user = userEvent.setup()
    render(<TabsHarness />)

    await user.click(screen.getByRole('tab', { name: 'Rooms' }))
    await user.keyboard('{ArrowRight}')
    expect(screen.getByRole('tab', { name: 'Amenities' })).toHaveAttribute('aria-selected', 'true')

    await user.keyboard('{End}')
    expect(screen.getByRole('tab', { name: 'Reviews' })).toHaveAttribute('aria-selected', 'true')

    await user.keyboard('{Home}')
    expect(screen.getByRole('tab', { name: 'Rooms' })).toHaveAttribute('aria-selected', 'true')

    // wraps around rather than getting stuck at the first tab
    await user.keyboard('{ArrowLeft}')
    expect(screen.getByRole('tab', { name: 'Reviews' })).toHaveAttribute('aria-selected', 'true')
  })
})

describe('Table on small screens', () => {
  it('labels every cell, so a row can be read as a card', () => {
    render(
      <Table
        columns={[
          { key: 'email', header: 'Email', render: (row: { email: string }) => row.email },
          { key: 'role', header: 'Role', render: () => 'USER' },
        ]}
        rows={[{ email: 'elif@example.com' }]}
        keyOf={(row) => row.email}
        caption="Users"
      />,
    )

    const cell = screen.getByText('elif@example.com')
    expect(cell).toHaveAttribute('data-label', 'Email')
    expect(screen.getByText('USER')).toHaveAttribute('data-label', 'Role')
  })
})

describe('Modal focus handling', () => {
  function ModalHarness() {
    const [open, setOpen] = useState(false)
    return (
      <>
        <button type="button" onClick={() => setOpen(true)}>
          Delete review
        </button>
        <Modal
          open={open}
          title="Delete this review?"
          onClose={() => setOpen(false)}
          footer={
            <>
              <button type="button" onClick={() => setOpen(false)}>
                Cancel
              </button>
              <button type="button" onClick={() => setOpen(false)}>
                Delete
              </button>
            </>
          }
        >
          <p>This cannot be undone.</p>
        </Modal>
      </>
    )
  }

  it('moves focus into the dialog, cycles inside it and gives focus back on close', async () => {
    const user = userEvent.setup()
    render(<ModalHarness />)

    const opener = screen.getByRole('button', { name: 'Delete review' })
    await user.click(opener)

    const dialog = screen.getByRole('dialog', { name: 'Delete this review?' })
    const cancel = within(dialog).getByRole('button', { name: 'Cancel' })
    const remove = within(dialog).getByRole('button', { name: 'Delete' })
    expect(cancel).toHaveFocus()

    // Tab from the last control wraps back to the first one inside the dialog
    await user.tab()
    expect(remove).toHaveFocus()
    await user.tab()
    expect(cancel).toHaveFocus()

    await user.keyboard('{Escape}')
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(opener).toHaveFocus()
  })
})
