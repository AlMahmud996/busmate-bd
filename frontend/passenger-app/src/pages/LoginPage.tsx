import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError, describeError } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'

export default function LoginPage() {
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')
  const [tried, setTried] = useState(false)
  const [busy, setBusy] = useState(false)
  const [serverError, setServerError] = useState('')
  const { login } = useAuth()
  const navigate = useNavigate()

  const identifierError = identifier.trim() === '' ? 'Enter your phone number or email.' : ''
  const passwordError = password === '' ? 'Enter your password.' : ''

  async function submit(event: FormEvent) {
    event.preventDefault()
    setTried(true)
    setServerError('')
    if (identifierError !== '' || passwordError !== '') return
    setBusy(true)
    try {
      await login(identifier.trim(), password)
      navigate('/')
    } catch (error) {
      if (error instanceof ApiError && error.code === 'INVALID_CREDENTIALS') {
        setServerError('Wrong phone, email or password.')
      } else {
        setServerError(describeError(error))
      }
      setBusy(false)
    }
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
          {serverError !== '' && (
            <div role="alert" className="alert alert-error">
              <span>{serverError}</span>
            </div>
          )}
          <button type="submit" className="btn btn-primary" disabled={busy}>
            {busy ? 'Logging in' : 'Log in'}
          </button>
          <p className="text-center text-sm text-base-content/70">
            No account yet? Registration comes next. <Link to="/" className="link">Back to search</Link>
          </p>
        </div>
      </form>
    </section>
  )
}
