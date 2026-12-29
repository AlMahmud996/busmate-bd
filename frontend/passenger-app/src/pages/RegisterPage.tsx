import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { register } from '../api/auth.ts'
import { ApiError, describeError } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { checkEmail, checkFullName, checkPassword, checkPhone, normalizePhone } from '../lib/validation.ts'

type Field = 'full_name' | 'phone' | 'email' | 'password' | 'repeat'

export default function RegisterPage() {
  const [fullName, setFullName] = useState('')
  const [phone, setPhone] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [repeat, setRepeat] = useState('')
  const [tried, setTried] = useState(false)
  const [busy, setBusy] = useState(false)
  const [serverError, setServerError] = useState('')
  const [serverFields, setServerFields] = useState<Record<string, string>>({})
  const [loginFailed, setLoginFailed] = useState('')
  const { login } = useAuth()
  const navigate = useNavigate()

  const errors: Record<Field, string> = {
    full_name: checkFullName(fullName),
    phone: checkPhone(phone),
    email: checkEmail(email),
    password: checkPassword(password, phone, email),
    repeat: repeat === password ? '' : 'The two passwords are different.',
  }
  const hasErrors = Object.values(errors).some((message) => message !== '')

  function messageFor(field: Field): string {
    if (serverFields[field] !== undefined) return serverFields[field]
    return tried ? errors[field] : ''
  }

  function showRegisterError(error: unknown) {
    if (error instanceof ApiError && error.code === 'ACCOUNT_EXISTS') {
      setServerError('An account with this phone number or email already exists.')
    } else if (error instanceof ApiError && error.code === 'VALIDATION_FAILED' && error.fields.length > 0) {
      const mapped: Record<string, string> = {}
      for (const problem of error.fields) {
        if (problem.field !== '' && mapped[problem.field] === undefined) mapped[problem.field] = problem.message
      }
      setServerFields(mapped)
      setServerError('Some fields need another look.')
    } else {
      setServerError(describeError(error))
    }
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    setTried(true)
    setServerError('')
    setServerFields({})
    if (hasErrors) return
    setBusy(true)
    const identifier = normalizePhone(phone)
    try {
      await register({
        full_name: fullName.trim(),
        phone: identifier,
        ...(email.trim() === '' ? {} : { email: email.trim() }),
        password,
      })
    } catch (error) {
      showRegisterError(error)
      setBusy(false)
      return
    }
    try {
      await login(identifier, password)
      navigate('/')
    } catch (error) {
      setLoginFailed(describeError(error))
      setBusy(false)
    }
  }

  if (loginFailed !== '') {
    return (
      <section className="mx-auto max-w-md">
        <div role="alert" className="alert alert-warning">
          <span>Your account was created, but logging in failed. {loginFailed}</span>
        </div>
        <Link to="/login" className="btn btn-primary mt-4">
          Log in
        </Link>
      </section>
    )
  }

  return (
    <section className="mx-auto max-w-md">
      <h1 className="mb-6 text-3xl font-bold">Create an account</h1>
      <form onSubmit={submit} className="card bg-base-100 shadow" noValidate>
        <div className="card-body gap-4">
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Full name</span>
            <input
              className="input w-full"
              autoComplete="name"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
            />
            {messageFor('full_name') !== '' && <span className="text-sm text-error">{messageFor('full_name')}</span>}
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Mobile number</span>
            <input
              className="input w-full"
              type="tel"
              autoComplete="tel"
              placeholder="01712345678"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
            />
            {messageFor('phone') !== '' && <span className="text-sm text-error">{messageFor('phone')}</span>}
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Email (optional)</span>
            <input
              className="input w-full"
              type="email"
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
            {messageFor('email') !== '' && <span className="text-sm text-error">{messageFor('email')}</span>}
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Password</span>
            <input
              type="password"
              className="input w-full"
              autoComplete="new-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
            {messageFor('password') !== '' && <span className="text-sm text-error">{messageFor('password')}</span>}
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Repeat the password</span>
            <input
              type="password"
              className="input w-full"
              autoComplete="new-password"
              value={repeat}
              onChange={(e) => setRepeat(e.target.value)}
            />
            {messageFor('repeat') !== '' && <span className="text-sm text-error">{messageFor('repeat')}</span>}
          </label>
          {serverError !== '' && (
            <div role="alert" className="alert alert-error">
              <span>{serverError}</span>
            </div>
          )}
          <button type="submit" className="btn btn-primary" disabled={busy}>
            {busy ? 'Creating the account' : 'Create account'}
          </button>
          <p className="text-center text-sm text-base-content/70">
            Already have an account? <Link to="/login" className="link">Log in</Link>
          </p>
        </div>
      </form>
    </section>
  )
}
