import { beforeEach, describe, expect, it } from 'vitest'
import type { Booking } from '../../api/bookings'
import { deletePackage, getPackage, isLocked, listPackages, partStatus, savePackage } from './saved-packages'

const own = { city: 'Lisbon', origin: 'IST', startDate: '2027-01-10', endDate: '2027-01-12', travelers: 1, activities: [] }

describe('saved packages', () => {
  beforeEach(() => window.localStorage.clear())

  it('keeps a package for the user that made it, the newest first', () => {
    savePackage(1, { id: 'a', savedAt: '', own, plan: {}, bookings: {} })
    savePackage(1, { id: 'b', savedAt: '', own, plan: {}, bookings: {} })
    savePackage(2, { id: 'c', savedAt: '', own, plan: {}, bookings: {} })
    expect(listPackages(1).map((item) => item.id)).toEqual(['b', 'a'])
    expect(listPackages(2).map((item) => item.id)).toEqual(['c'])
  })

  it('replaces a package that is kept again, where it stands', () => {
    savePackage(1, { id: 'a', savedAt: '', own, plan: {}, bookings: {} })
    savePackage(1, { id: 'b', savedAt: '', own, plan: {}, bookings: {} })
    savePackage(1, { id: 'a', savedAt: '', own: { ...own, city: 'Porto' }, plan: {}, bookings: { flight: 5 } })
    expect(listPackages(1).map((item) => item.id)).toEqual(['b', 'a'])
    expect(getPackage(1, 'a')?.own.city).toBe('Porto')
    expect(getPackage(1, 'a')?.bookings.flight).toBe(5)
  })

  it('deletes one package', () => {
    savePackage(1, { id: 'a', savedAt: '', own, plan: {}, bookings: {} })
    deletePackage(1, 'a')
    expect(listPackages(1)).toEqual([])
  })

  it('names the state of a part from its booking', () => {
    const make = (status: string) => ({ status }) as Booking
    expect(partStatus(undefined)).toBe('none')
    expect(partStatus(make('PENDING_PAYMENT'))).toBe('pending')
    expect(partStatus(make('CONFIRMED'))).toBe('paid')
    expect(partStatus(make('EXPIRED'))).toBe('expired')
    expect(partStatus(make('CANCELLED'))).toBe('cancelled')
    expect(isLocked('pending')).toBe(true)
    expect(isLocked('paid')).toBe(true)
    expect(isLocked('cancelled')).toBe(false)
  })
})
