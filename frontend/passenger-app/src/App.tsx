import { Link, Route, Routes } from 'react-router-dom'
import RequireAuth from './auth/RequireAuth.tsx'
import { useAuth } from './auth/useAuth.ts'
import LoginPage from './pages/LoginPage.tsx'
import ProfilePage from './pages/ProfilePage.tsx'
import RegisterPage from './pages/RegisterPage.tsx'
import ResultsPage from './pages/ResultsPage.tsx'
import SearchPage from './pages/SearchPage.tsx'
import SeatMapPage from './pages/SeatMapPage.tsx'

export default function App() {
  const { status, user, logout } = useAuth()

  return (
    <div className="min-h-screen bg-base-200">
      <header className="bg-base-100 shadow-sm">
        <div className="mx-auto flex max-w-5xl items-center justify-between px-4 py-3">
          <Link to="/" className="text-xl font-bold">
            BusMate BD
          </Link>
          {status === 'authenticated' && user !== null && (
            <div className="flex items-center gap-3">
              <Link to="/profile" className="link link-hover text-sm">
                {user.full_name}
              </Link>
              <button type="button" className="btn btn-ghost btn-sm" onClick={() => void logout()}>
                Log out
              </button>
            </div>
          )}
          {status === 'anonymous' && (
            <div className="flex items-center gap-2">
              <Link to="/login" className="btn btn-ghost btn-sm">
                Log in
              </Link>
              <Link to="/register" className="btn btn-primary btn-sm">
                Register
              </Link>
            </div>
          )}
        </div>
      </header>
      <main className="mx-auto max-w-5xl px-4 py-6">
        <div role="alert" className="alert alert-warning mb-6">
          <span>Demo data. These screens are not connected to the backend yet.</span>
        </div>
        <Routes>
          <Route path="/" element={<SearchPage />} />
          <Route path="/trips" element={<ResultsPage />} />
          <Route path="/trip" element={<SeatMapPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route element={<RequireAuth />}>
            <Route path="/profile" element={<ProfilePage />} />
          </Route>
          <Route path="*" element={<p>Page not found.</p>} />
        </Routes>
      </main>
    </div>
  )
}
