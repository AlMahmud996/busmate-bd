// Demo data with the same shape as the planned API. It is replaced by real calls
// to the Trip Service and the Booking Service, one screen at a time.

export const CITIES = [
  'Dhaka',
  'Chattogram',
  'Sylhet',
  'Khulna',
  'Rajshahi',
  'Cox’s Bazar',
  'Barishal',
  'Rangpur',
]

export interface Trip {
  index: number
  operator: string
  busType: 'AC' | 'Non-AC'
  from: string
  to: string
  departsAt: string
  arrivesAt: string
  fare: string
  currency: 'BDT'
  seatsLeft: number
}

export type Gender = 'MALE' | 'FEMALE' | 'UNDISCLOSED'
export type SeatColumn = 'A' | 'B' | 'C' | 'D'

export interface Seat {
  id: string
  row: number
  column: SeatColumn
  status: 'AVAILABLE' | 'HELD' | 'CONFIRMED'
  /** Shown only on CONFIRMED seats (SRS BR-13). */
  gender?: Gender
}

const OPERATORS = [
  'Padma Express',
  'Meghna Liner',
  'Surma Travels',
  'Jamuna Coach',
  'Karnaphuli Line',
  'Teesta Express',
]
const DEPARTURES = ['06:30', '09:00', '14:00', '21:30', '23:00']
const COLUMNS: SeatColumn[] = ['A', 'B', 'C', 'D']
const ROWS = 10

function hash(text: string): number {
  let h = 2166136261
  for (let i = 0; i < text.length; i++) {
    h ^= text.charCodeAt(i)
    h = Math.imul(h, 16777619)
  }
  return h >>> 0
}

function random(seed: number): () => number {
  let a = seed
  return () => {
    a = (a + 0x6d2b79f5) | 0
    let t = Math.imul(a ^ (a >>> 15), 1 | a)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

function seatKey(from: string, to: string, date: string, index: number): string {
  return `${from}|${to}|${date}|${index}`
}

export function buildSeats(key: string): Seat[] {
  const next = random(hash(key))
  const seats: Seat[] = []
  for (let row = 1; row <= ROWS; row++) {
    for (const column of COLUMNS) {
      const roll = next()
      const id = `${row}${column}`
      if (roll < 0.35) {
        const g = next()
        const gender: Gender = g < 0.5 ? 'MALE' : g < 0.85 ? 'FEMALE' : 'UNDISCLOSED'
        seats.push({ id, row, column, status: 'CONFIRMED', gender })
      } else if (roll < 0.42) {
        seats.push({ id, row, column, status: 'HELD' })
      } else {
        seats.push({ id, row, column, status: 'AVAILABLE' })
      }
    }
  }
  return seats
}

export function searchTrips(from: string, to: string, date: string): Trip[] {
  if (!from || !to || from === to || !date) return []
  const base = hash(`${from}>${to}`)
  const fare = 600 + (base % 25) * 50
  const duration = 330 + (base % 6) * 30
  return DEPARTURES.map((time, index) => {
    const departs = new Date(`${date}T${time}:00+06:00`)
    const arrives = new Date(departs.getTime() + duration * 60_000)
    const seats = buildSeats(seatKey(from, to, date, index))
    const busType = (base + index) % 3 === 0 ? 'Non-AC' : 'AC'
    return {
      index,
      operator: OPERATORS[(base + index) % OPERATORS.length],
      busType,
      from,
      to,
      departsAt: departs.toISOString(),
      arrivesAt: arrives.toISOString(),
      fare: (busType === 'AC' ? fare + 300 : fare).toFixed(2),
      currency: 'BDT',
      seatsLeft: seats.filter((s) => s.status === 'AVAILABLE').length,
    }
  })
}

export function findTrip(from: string, to: string, date: string, index: number): Trip | undefined {
  return searchTrips(from, to, date)[index]
}

export function seatsForTrip(trip: Trip, date: string): Seat[] {
  return buildSeats(seatKey(trip.from, trip.to, date, trip.index))
}
