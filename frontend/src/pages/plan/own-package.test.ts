import { describe, expect, it } from 'vitest'
import { offer } from '../flights/test-data'
import { activitiesOn, blocksOn, checkOutOn, daysOf, flightSlicesOn, moveBlock, stayOn } from './own-package'

describe('own package days', () => {
  it('counts both ends', () => {
    expect(daysOf('2027-01-10', '2027-01-12')).toEqual(['2027-01-10', '2027-01-11', '2027-01-12'])
  })

  it('puts a stay on its nights and not on the day of leaving', () => {
    const plan = { hotel: { stay: { checkIn: '2027-01-10', checkOut: '2027-01-13', adults: 1, rooms: 1 } } } as never
    expect(daysOf('2027-01-10', '2027-01-13').filter((day) => stayOn(plan, day))).toEqual([
      '2027-01-10',
      '2027-01-11',
      '2027-01-12',
    ])
  })

  it('shows a flight on the day its direction leaves', () => {
    const flight = offer()
    const day = flight.slices[0].departingAtLocal.slice(0, 10)
    expect(flightSlicesOn({ flight: { offer: flight, travelers: 1 } }, day).length).toBeGreaterThan(0)
    expect(flightSlicesOn({ flight: { offer: flight, travelers: 1 } }, '1999-01-01')).toEqual([])
  })

  it('orders the things to do by time', () => {
    const own = {
      city: 'Lisbon',
      origin: '',
      startDate: 'a',
      endDate: 'b',
      travelers: 1,
      activities: [
        { id: '1', day: 'd', title: 'Dinner', time: '20:00' },
        { id: '2', day: 'd', title: 'Museum', time: '10:00' },
        { id: '3', day: 'x', title: 'Other', time: '' },
      ],
    }
    expect(activitiesOn(own, 'd').map((a) => a.title)).toEqual(['Museum', 'Dinner'])
  })
})

describe('order of a day', () => {
  const own = {
    city: 'Lisbon',
    origin: '',
    startDate: '2027-01-10',
    endDate: '2027-01-12',
    travelers: 1,
    activities: [
      { id: '1', day: '2027-01-10', title: 'Museum', time: '10:00' },
      { id: '2', day: '2027-01-10', title: 'Dinner', time: '20:00' },
    ],
  }
  const plan = { hotel: { stay: { checkIn: '2027-01-10', checkOut: '2027-01-12', adults: 1, rooms: 1 } } } as never

  it('starts with the stay, then the things by time', () => {
    expect(blocksOn(own, plan, '2027-01-10').map((block) => block.id)).toEqual(['stay', 'a:1', 'a:2'])
  })

  it('keeps the order the traveller dragged', () => {
    const moved = moveBlock(own, plan, '2027-01-10', 'a:2', 'stay')
    expect(blocksOn(moved, plan, '2027-01-10').map((block) => block.id)).toEqual(['a:2', 'stay', 'a:1'])
    const last = moveBlock(moved, plan, '2027-01-10', 'a:2', null)
    expect(blocksOn(last, plan, '2027-01-10').map((block) => block.id)).toEqual(['stay', 'a:1', 'a:2'])
  })
})

describe('the day of leaving', () => {
  const own = { city: 'Lisbon', origin: 'IST', startDate: '2027-01-10', endDate: '2027-01-13', travelers: 1, activities: [] }
  const plan = { hotel: { stay: { checkIn: '2027-01-10', checkOut: '2027-01-13' } } } as never

  it('is the check-out of the stay, first on the day, and not a night of it', () => {
    expect(checkOutOn(plan, '2027-01-13')).not.toBeNull()
    expect(checkOutOn(plan, '2027-01-12')).toBeNull()
    expect(stayOn(plan, '2027-01-13')).toBeNull()
    expect(blocksOn(own, plan, '2027-01-13').map((block) => block.id)).toEqual(['checkout'])
    expect(blocksOn(own, plan, '2027-01-12').map((block) => block.id)).toEqual(['stay'])
  })
})
