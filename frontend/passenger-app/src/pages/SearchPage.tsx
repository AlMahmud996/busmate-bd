import { useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { todayInDhaka } from '../lib/format.ts'
import { CITIES } from '../mock.ts'

export default function SearchPage() {
  const navigate = useNavigate()
  const [from, setFrom] = useState('Dhaka')
  const [to, setTo] = useState('Chattogram')
  const [date, setDate] = useState(todayInDhaka())

  const sameCity = from === to
  const canSearch = from !== '' && to !== '' && !sameCity && date !== ''

  function submit(event: FormEvent) {
    event.preventDefault()
    if (!canSearch) return
    navigate(`/trips?${new URLSearchParams({ from, to, date })}`)
  }

  return (
    <section className="mx-auto max-w-xl">
      <h1 className="mb-1 text-3xl font-bold">Where are you going?</h1>
      <p className="mb-6 text-base-content/70">Search buses between cities in Bangladesh.</p>
      <form onSubmit={submit} className="card bg-base-100 shadow">
        <div className="card-body gap-4">
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">From</span>
            <select className="select w-full" value={from} onChange={(e) => setFrom(e.target.value)}>
              {CITIES.map((city) => (
                <option key={city}>{city}</option>
              ))}
            </select>
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">To</span>
            <select className="select w-full" value={to} onChange={(e) => setTo(e.target.value)}>
              {CITIES.map((city) => (
                <option key={city}>{city}</option>
              ))}
            </select>
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Date</span>
            <input
              type="date"
              className="input w-full"
              value={date}
              min={todayInDhaka()}
              onChange={(e) => setDate(e.target.value)}
            />
          </label>
          {sameCity && <p className="text-sm text-error">Choose two different cities.</p>}
          <button type="submit" className="btn btn-primary" disabled={!canSearch}>
            Search buses
          </button>
        </div>
      </form>
    </section>
  )
}
