import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { changePassword, fetchAccount, updateName } from '../api/auth.ts'
import type { Account } from '../api/auth.ts'
import { ApiError, describeError } from '../api/client.ts'
import { useAuth } from '../auth/useAuth.ts'
import { checkFullName, checkPassword } from '../lib/validation.ts'

type PasswordField = 'current' | 'next' | 'repeat'

function formatDate(iso: string): string {
  const date = new Date(iso)
  return Number.isNaN(date.getTime())
    ? iso
    : date.toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric' })
}

export default function ProfilePage() {
  const { renameUser, logout } = useAuth()
  const navigate = useNavigate()
  const [account, setAccount] = useState<Account | null>(null)
  const [loadError, setLoadError] = useState('')

  const [name, setName] = useState('')
  const [nameTried, setNameTried] = useState(false)
  const [nameBusy, setNameBusy] = useState(false)
  const [nameSaved, setNameSaved] = useState(false)
  const [nameError, setNameError] = useState('')

  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [repeat, setRepeat] = useState('')
  const [passwordTried, setPasswordTried] = useState(false)
  const [passwordBusy, setPasswordBusy] = useState(false)
  const [passwordError, setPasswordError] = useState('')
  const [passwordFields, setPasswordFields] = useState<Record<string, string>>({})

  useEffect(() => {
    let cancelled = false
    fetchAccount()
      .then((loaded) => {
        if (cancelled) return
        setAccount(loaded)
        setName(loaded.full_name)
      })
      .catch((error: unknown) => {
        if (!cancelled) setLoadError(describeError(error))
      })
    return () => {
      cancelled = true
    }
  }, [])

  const nameProblem = checkFullName(name)
  const passwordProblems: Record<PasswordField, string> = {
    current: current === '' ? 'Enter your current password.' : '',
    next: checkPassword(next, account?.phone ?? '', account?.email ?? ''),
    repeat: repeat === next ? '' : 'The two passwords are different.',
  }

  function passwordMessage(field: PasswordField): string {
    const fromServer = passwordFields[field]
    if (fromServer !== undefined) return fromServer
    return passwordTried ? passwordProblems[field] : ''
  }

  async function saveName(event: FormEvent) {
    event.preventDefault()
    setNameTried(true)
    setNameSaved(false)
    setNameError('')
    if (nameProblem !== '') return
    setNameBusy(true)
    try {
      const updated = await updateName(name.trim())
      setAccount(updated)
      setName(updated.full_name)
      renameUser(updated.full_name)
      setNameSaved(true)
    } catch (error) {
      setNameError(error instanceof ApiError && error.fields.length > 0 ? error.fields[0].message : describeError(error))
    }
    setNameBusy(false)
  }

  async function savePassword(event: FormEvent) {
    event.preventDefault()
    setPasswordTried(true)
    setPasswordError('')
    setPasswordFields({})
    if (Object.values(passwordProblems).some((message) => message !== '')) return
    setPasswordBusy(true)
    try {
      await changePassword(current, next)
    } catch (error) {
      if (error instanceof ApiError && error.code === 'INVALID_CREDENTIALS') {
        setPasswordFields({ current: 'Your current password is wrong.' })
      } else if (error instanceof ApiError && error.code === 'VALIDATION_FAILED' && error.fields.length > 0) {
        const mapped: Record<string, string> = {}
        for (const problem of error.fields) {
          if (problem.field === 'new_password') mapped.next = problem.message
          if (problem.field === 'current_password') mapped.current = problem.message
        }
        setPasswordFields(mapped)
        if (Object.keys(mapped).length === 0) setPasswordError('Some fields need another look.')
      } else {
        setPasswordError(describeError(error))
      }
      setPasswordBusy(false)
      return
    }
    // The server has revoked every refresh token, so the session ends here. The login page
    // comes first, because the guard around this page would otherwise redirect to it as well.
    navigate('/login', { replace: true, state: { notice: 'Password changed. Log in with the new password.' } })
    void logout()
  }

  if (loadError !== '') {
    return (
      <div role="alert" className="alert alert-error">
        <span>{loadError}</span>
      </div>
    )
  }
  if (account === null) {
    return <p className="text-base-content/70">Loading your account</p>
  }

  return (
    <section className="mx-auto flex max-w-md flex-col gap-6">
      <h1 className="text-3xl font-bold">Your account</h1>

      <div className="card bg-base-100 shadow">
        <div className="card-body gap-2">
          <dl className="grid grid-cols-[8rem_1fr] gap-y-2 text-sm">
            <dt className="text-base-content/70">Name</dt>
            <dd>{account.full_name}</dd>
            <dt className="text-base-content/70">Mobile number</dt>
            <dd>{account.phone ?? 'Not given'}</dd>
            <dt className="text-base-content/70">Email</dt>
            <dd>{account.email ?? 'Not given'}</dd>
            <dt className="text-base-content/70">Member since</dt>
            <dd>{formatDate(account.created_at)}</dd>
          </dl>
          <p className="text-sm text-base-content/70">Your phone number and email cannot be changed yet.</p>
        </div>
      </div>

      <form onSubmit={saveName} className="card bg-base-100 shadow" noValidate>
        <div className="card-body gap-4">
          <h2 className="card-title">Change your name</h2>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Full name</span>
            <input
              className="input w-full"
              autoComplete="name"
              value={name}
              onChange={(e) => setName(e.target.value)}
            />
            {nameTried && nameProblem !== '' && <span className="text-sm text-error">{nameProblem}</span>}
          </label>
          {nameError !== '' && (
            <div role="alert" className="alert alert-error">
              <span>{nameError}</span>
            </div>
          )}
          {nameSaved && (
            <div role="status" className="alert alert-success">
              <span>Name saved.</span>
            </div>
          )}
          <button type="submit" className="btn btn-primary" disabled={nameBusy}>
            {nameBusy ? 'Saving' : 'Save name'}
          </button>
        </div>
      </form>

      <form onSubmit={savePassword} className="card bg-base-100 shadow" noValidate>
        <div className="card-body gap-4">
          <h2 className="card-title">Change your password</h2>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Current password</span>
            <input
              type="password"
              className="input w-full"
              autoComplete="current-password"
              value={current}
              onChange={(e) => setCurrent(e.target.value)}
            />
            {passwordMessage('current') !== '' && (
              <span className="text-sm text-error">{passwordMessage('current')}</span>
            )}
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">New password</span>
            <input
              type="password"
              className="input w-full"
              autoComplete="new-password"
              value={next}
              onChange={(e) => setNext(e.target.value)}
            />
            {passwordMessage('next') !== '' && <span className="text-sm text-error">{passwordMessage('next')}</span>}
          </label>
          <label className="flex flex-col gap-1">
            <span className="text-sm font-medium">Repeat the new password</span>
            <input
              type="password"
              className="input w-full"
              autoComplete="new-password"
              value={repeat}
              onChange={(e) => setRepeat(e.target.value)}
            />
            {passwordMessage('repeat') !== '' && (
              <span className="text-sm text-error">{passwordMessage('repeat')}</span>
            )}
          </label>
          {passwordError !== '' && (
            <div role="alert" className="alert alert-error">
              <span>{passwordError}</span>
            </div>
          )}
          <p className="text-sm text-base-content/70">You will be logged out and have to log in with the new password.</p>
          <button type="submit" className="btn btn-primary" disabled={passwordBusy}>
            {passwordBusy ? 'Changing the password' : 'Change password'}
          </button>
        </div>
      </form>
    </section>
  )
}
