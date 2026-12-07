import { Link, useSearchParams } from 'react-router-dom'
import { formatDay, formatTaka, formatTime } from '../lib/format.ts'
import { searchTrips } from '../mock.ts'

export default function ResultsPage() {
  const [params] = useSearchParams()
  const from = params.get('from') ?? ''
  const to = params.get('to') ?? ''
  const date = params.get('date') ?? ''
  const trips = searchTrips(from, to, date)

  return (
    <section>
      <Link to="/" className="link text-sm">
        ← Change search
      </Link>
      <h1 className="mb-1 mt-2 text-2xl font-bold">
        {from} → {to}
      </h1>
      {trips.length > 0 && (
        <p className="mb-4 text-base-content/70">
          {formatDay(trips[0].departsAt)} · {trips.length} buses
        </p>
      )}
      {trips.length === 0 && (
        <div className="card bg-base-100 shadow">
          <div className="card-body">
            <p>No buses found for this search. Try another route or date.</p>
          </div>
        </div>
      )}
      <ul className="flex flex-col gap-3">
        {trips.map((trip) => {
          const nextDay = formatDay(trip.arrivesAt) !== formatDay(trip.departsAt)
          const query = new URLSearchParams({ from, to, date, n: String(trip.index) })
          return (
            <li key={trip.index} className="card bg-base-100 shadow">
              <div className="card-body flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  <p className="font-semibold">
                    {trip.operator} <span className="badge badge-outline ml-1">{trip.busType}</span>
                  </p>
                  <p className="text-lg">
                    {formatTime(trip.departsAt)} → {formatTime(trip.arrivesAt)}
                    {nextDay && <span className="ml-1 text-sm text-base-content/60">+1 day</span>}
                  </p>
                  <p className="text-sm text-base-content/70">{trip.seatsLeft} seats left</p>
                </div>
                <div className="flex items-center gap-4">
                  <p className="text-xl font-bold">{formatTaka(trip.fare)}</p>
                  <Link to={`/trip?${query}`} className="btn btn-primary">
                    Select seats
                  </Link>
                </div>
              </div>
            </li>
          )
        })}
      </ul>
    </section>
  )
}
