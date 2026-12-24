import { render, screen } from '@testing-library/react'
import { expect, it } from 'vitest'
import { ResultList } from './ResultList'

it('shows a large spinner in the middle while the provider is being asked', () => {
  const { container } = render(
    <ResultList items={[]} renderItem={() => null} keyOf={() => 0} loading />,
  )
  expect(screen.getByText('Waiting for results')).toBeInTheDocument()
  expect(container.querySelector('.result-list__loading .spinner')).not.toBeNull()
})
