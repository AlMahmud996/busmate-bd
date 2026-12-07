import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'

export default function LoginPage() {
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')
  const [tried, setTried] = useState(false)
  const [sent, setSent] = useState(false)

  const identifierError = identifier.trim() === '' ? 'Enter your phone number or email.' : ''
  const passwordError = password.length < 8 || password.length > 72 ? 'The password has 8 to 72 characters.' : ''

  function submit(event: FormEvent) {
    event.preventDefault()
    setTried(true)
    if (identifierError === '' && passwordError === '') setSent(true)
  }

  return (
    <section className="mx-auto max-w-md">
      <h1 className="mb-6 text-3xl font-bold">Log in</h1>
      <form onSubmit={submit} className="card bg-base-100 shadow" noValidate>
        <div className="card-body gap-4">
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Phone or email</span>
            <input
              className="input w-full"
              autoComplete="username"
              value={identifier}
              onChange={(e) => setIdentifier(e.target.value)}
            />
            {tried && identifierError !== '' && <span className="text-sm text-error">{identifierError}</span>}
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Password</span>
            <input
              type="password"
              className="input w-full"
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
            {tried && passwordError !== '' && <span className="text-sm text-error">{passwordError}</span>}
          </label>
          {sent && (
            <div role="alert" className="alert alert-info">
              <span>The login API is not connected yet. This is the next step.</span>
            </div>
          )}
          <button type="submit" className="btn btn-primary">
            Log in
          </button>
          <p className="text-center text-sm text-base-content/70">
            No account yet? Registration comes next. <Link to="/" className="link">Back to search</Link>
          </p>
        </div>
      </form>
    </section>
  )
}
