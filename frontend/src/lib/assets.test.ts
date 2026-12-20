import { describe, expect, it } from 'vitest'
import { assetUrl } from './assets'

describe('assetUrl', () => {
  it('puts the backend address before an uploaded picture', () => {
    expect(assetUrl('/uploads/a.jpg')).toMatch(/^https?:\/\/[^/]+\/uploads\/a\.jpg$/)
    expect(assetUrl('/uploads/a.jpg')).not.toContain('/api/')
  })

  it('leaves other addresses as they are', () => {
    expect(assetUrl('https://x.test/a.jpg')).toBe('https://x.test/a.jpg')
    expect(assetUrl('/images/a.jpg')).toBe('/images/a.jpg')
  })
})
