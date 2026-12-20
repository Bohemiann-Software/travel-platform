import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { SearchPage } from './SearchPage'

describe('SearchPage', () => {
  it('offers the five ways to plan a trip', () => {
    render(
      <MemoryRouter>
        <SearchPage />
      </MemoryRouter>,
    )

    const links = screen.getAllByRole('link')
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      '/flights',
      '/hotels',
      '/flights?plan=both',
      '/plan',
      '/packages',
    ])
    expect(screen.getByRole('link', { name: /Flight only/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Hotel only/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Flight and hotel/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Make your own package/ })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Choose an existing package/ })).toBeInTheDocument()
  })
})
