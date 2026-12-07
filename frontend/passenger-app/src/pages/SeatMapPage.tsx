import { useEffect, useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { formatCountdown, formatDay, formatTaka, formatTime, multiplyMoney } from '../lib/format.ts'
import { findTrip, seatsForTrip } from '../mock.ts'
import type { Gender, Seat, SeatColumn } from '../mock.ts'

const MAX_SEATS = 4
const HOLD_MILLISECONDS = 5 * 60 * 1000
const LEFT: SeatColumn[] = ['A', 'B']
const RIGHT: SeatColumn[] = ['C', 'D']

function genderIcon(gender: Gender | undefined): string {
  if (gender === 'MALE') return '♂'
  if (gender === 'FEMALE') return '♀'
  return '•'
}

function describe(seat: Seat, selected: boolean): string {
  if (seat.status === 'CONFIRMED') return `Seat ${seat.id}, booked`
  if (seat.status === 'HELD') return `Seat ${seat.id}, held by someone else`
  return `Seat ${seat.id}, ${selected ? 'selected' : 'available'}`
}

interface SeatButtonProps {
  seat: Seat
  selected: boolean
  locked: boolean
  onToggle: (id: string) => void
}

function SeatButton({ seat, selected, locked, onToggle }: SeatButtonProps) {
  const base = 'flex h-10 w-10 items-center justify-center rounded-md border font-medium transition'
  let style = 'cursor-pointer border-base-300 bg-base-100 hover:border-primary'
  let label = seat.id
  let size = 'text-xs'
  let disabled = false
  if (seat.status === 'CONFIRMED') {
    style = 'cursor-not-allowed border-base-300 bg-base-300 text-base-content/80'
    label = genderIcon(seat.gender)
    size = 'text-lg'
    disabled = true
  } else if (seat.status === 'HELD') {
    style = 'cursor-not-allowed border-warning bg-warning/30 text-base-content/70'
    disabled = true
  } else if (selected) {
    style = 'cursor-pointer border-primary bg-primary text-primary-content'
  }
  return (
    <button
      type="button"
      className={`${base} ${size} ${style}`}
      disabled={disabled || (locked && !selected)}
      aria-label={describe(seat, selected)}
      aria-pressed={selected}
      onClick={() => onToggle(seat.id)}
    >
      {label}
    </button>
  )
}

function LegendItem({ className, children }: { className: string; children: string }) {
  return (
    <span className="flex items-center gap-2 text-sm">
      <span className={`inline-block h-4 w-4 rounded border ${className}`} />
      {children}
    </span>
  )
}

export default function SeatMapPage() {
  const [params] = useSearchParams()
  const from = params.get('from') ?? ''
  const to = params.get('to') ?? ''
  const date = params.get('date') ?? ''
  const tripNumber = Number(params.get('n'))
  const trip = useMemo(() => findTrip(from, to, date, tripNumber), [from, to, date, tripNumber])

  const seats = useMemo(() => (trip ? seatsForTrip(trip, date) : []), [trip, date])
  const [selected, setSelected] = useState<string[]>([])
  const [holdUntil, setHoldUntil] = useState<number | null>(null)
  const [now, setNow] = useState(() => Date.now())
  const [notice, setNotice] = useState('')

  useEffect(() => {
    if (holdUntil === null) return
    const timer = window.setInterval(() => setNow(Date.now()), 250)
    return () => window.clearInterval(timer)
  }, [holdUntil])

  const remaining = holdUntil === null ? 0 : holdUntil - now
  const holdExpired = holdUntil !== null && remaining <= 0

  if (!trip) {
    return (
      <section>
        <p>This trip was not found.</p>
        <Link to="/" className="link">
          Back to search
        </Link>
      </section>
    )
  }

  function toggle(id: string) {
    setNotice('')
    if (selected.includes(id)) {
      setSelected(selected.filter((s) => s !== id))
    } else if (selected.length >= MAX_SEATS) {
      setNotice(`You can book at most ${MAX_SEATS} seats at a time.`)
    } else {
      setSelected([...selected, id])
    }
  }

  function startHold() {
    setNotice('')
    setNow(Date.now())
    setHoldUntil(Date.now() + HOLD_MILLISECONDS)
  }

  function release() {
    setHoldUntil(null)
    setSelected([])
    setNotice('')
  }

  const holding = holdUntil !== null && !holdExpired
  const rows = Array.from(new Set(seats.map((s) => s.row)))
  const seatAt = (row: number, column: SeatColumn) => seats.find((s) => s.row === row && s.column === column)

  return (
    <section>
      <Link to={`/trips?${new URLSearchParams({ from, to, date })}`} className="link text-sm">
        ← Back to results
      </Link>
      <h1 className="mb-1 mt-2 text-2xl font-bold">
        {trip.operator} · {trip.busType}
      </h1>
      <p className="mb-6 text-base-content/70">
        {from} → {to} · {formatDay(trip.departsAt)} · {formatTime(trip.departsAt)} → {formatTime(trip.arrivesAt)}
      </p>

      <div className="grid gap-6 md:grid-cols-[auto_1fr]">
        <div className="card bg-base-100 shadow">
          <div className="card-body items-center">
            <p className="mb-2 rounded bg-base-200 px-4 py-1 text-xs uppercase tracking-wide text-base-content/60">
              Front of the bus
            </p>
            <div className="flex flex-col gap-2">
              {rows.map((row) => (
                <div key={row} className="flex items-center gap-2">
                  {LEFT.map((column) => {
                    const seat = seatAt(row, column)
                    return seat ? (
                      <SeatButton key={seat.id} seat={seat} selected={selected.includes(seat.id)} locked={holding} onToggle={toggle} />
                    ) : null
                  })}
                  <span className="w-6" />
                  {RIGHT.map((column) => {
                    const seat = seatAt(row, column)
                    return seat ? (
                      <SeatButton key={seat.id} seat={seat} selected={selected.includes(seat.id)} locked={holding} onToggle={toggle} />
                    ) : null
                  })}
                </div>
              ))}
            </div>
          </div>
        </div>

        <div className="flex flex-col gap-4">
          <div className="card bg-base-100 shadow">
            <div className="card-body gap-2">
              <h2 className="card-title text-base">Legend</h2>
              <LegendItem className="border-base-300 bg-base-100">Available</LegendItem>
              <LegendItem className="border-primary bg-primary">Selected by you</LegendItem>
              <LegendItem className="border-warning bg-warning/30">Held by someone else</LegendItem>
              <LegendItem className="border-base-300 bg-base-300">Booked (♂ ♀ • as the passenger chose)</LegendItem>
            </div>
          </div>

          <div className="card bg-base-100 shadow">
            <div className="card-body gap-3">
              <h2 className="card-title text-base">Your seats</h2>
              {selected.length === 0 && <p className="text-base-content/70">Pick up to {MAX_SEATS} seats.</p>}
              {selected.length > 0 && (
                <>
                  <p>{[...selected].sort().join(', ')}</p>
                  <p className="text-sm text-base-content/70">
                    {selected.length} × {formatTaka(trip.fare)}
                  </p>
                  <p className="text-xl font-bold">{formatTaka(multiplyMoney(trip.fare, selected.length))}</p>
                </>
              )}
              {notice !== '' && (
                <div role="alert" className="alert alert-info">
                  <span>{notice}</span>
                </div>
              )}
              {holdExpired && (
                <div role="alert" className="alert alert-error">
                  <span>Your hold ran out. Pick your seats again.</span>
                </div>
              )}
              {holding && (
                <div role="alert" className="alert alert-success">
                  <span>Seats held for {formatCountdown(remaining)}. Pay before the time runs out.</span>
                </div>
              )}
              {!holding && (
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={selected.length === 0}
                  onClick={() => {
                    if (holdExpired) release()
                    else startHold()
                  }}
                >
                  {holdExpired ? 'Start again' : 'Hold these seats for 5 minutes'}
                </button>
              )}
              {holding && (
                <div className="flex gap-2">
                  <button type="button" className="btn btn-primary flex-1" disabled>
                    Continue to payment (soon)
                  </button>
                  <button type="button" className="btn btn-outline" onClick={release}>
                    Release
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>
      </div>
    </section>
  )
}
