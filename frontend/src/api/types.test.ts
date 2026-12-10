import { describe, expect, it } from 'vitest'
import { hasRole } from './types'

describe('hasRole', () => {
  it('accepts the prefixed role names the backend returns', () => {
    expect(hasRole(['ROLE_USER', 'ROLE_ADMIN'], 'ADMIN')).toBe(true)
    expect(hasRole(['ROLE_USER'], 'ADMIN')).toBe(false)
    expect(hasRole(['ROLE_USER'], 'USER')).toBe(true)
  })

  it('also accepts unprefixed names, in case the contract changes', () => {
    expect(hasRole(['ADMIN'], 'ADMIN')).toBe(true)
  })

  it('treats a missing role list as no roles', () => {
    expect(hasRole(undefined, 'USER')).toBe(false)
    expect(hasRole(null, 'ADMIN')).toBe(false)
  })
})
