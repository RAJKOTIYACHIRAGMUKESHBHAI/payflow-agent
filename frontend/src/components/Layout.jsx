import { useEffect, useMemo, useRef, useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { clearAuth, getStoredAuth } from '../auth.js'

const navItems = [
  { to: '/dashboard', label: 'Dashboard' },
  { to: '/clients', label: 'Clients' },
  { to: '/invoices', label: 'Invoices' },
  { to: '/agent', label: 'Agent' },
  { to: '/settings', label: 'Settings' },
  { to: '/billing', label: 'Billing & Plans' },
]

function Layout() {
  const [showMenu, setShowMenu] = useState(false)
  const [avatarImageError, setAvatarImageError] = useState(false)
  const menuRef = useRef(null)
  const navigate = useNavigate()
  const { user } = getStoredAuth()
  const displayName = user?.name?.trim() || user?.email || 'User'
  const profileLetter = useMemo(
    () => (displayName?.trim()?.[0] || 'U').toUpperCase(),
    [displayName],
  )
  const logout = () => { clearAuth(); navigate('/login', { replace: true }) }

  useEffect(() => {
    function onClickOutside(event) {
      if (menuRef.current && !menuRef.current.contains(event.target)) {
        setShowMenu(false)
      }
    }
    document.addEventListener('mousedown', onClickOutside)
    return () => document.removeEventListener('mousedown', onClickOutside)
  }, [])

  return (
    <div className="app-shell">
      <aside className="sidebar" aria-label="Primary navigation">
        <div className="brand-row">
          <div className="agent-avatar" aria-hidden="true">
            {!avatarImageError ? (
              <img src="/agent-avatar.png" alt="" onError={() => setAvatarImageError(true)} />
            ) : (
              <svg viewBox="0 0 24 24" role="img" aria-label="Agent icon">
                <circle cx="12" cy="12" r="10" fill="#1d4ed8" />
                <path d="M8 13h8M9 9h.01M15 9h.01M10 16h4" stroke="#ffffff" strokeWidth="1.8" strokeLinecap="round" />
              </svg>
            )}
          </div>
          <div className="brand">PayFlow Agent</div>
        </div>
        <nav>
          {navItems.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
      </aside>

      <main className="content">
        <header className="topbar">
          <h1>PayFlow Console</h1>
          <div className="topbar-actions">
            <p className="sandbox-pill">PayPal Sandbox — test transactions</p>
            <div className="profile-menu" ref={menuRef}>
              <button
                type="button"
                className="profile-avatar-btn"
                onClick={() => setShowMenu((v) => !v)}
                aria-haspopup="menu"
                aria-expanded={showMenu}
                aria-label="User menu"
              >
                {profileLetter}
              </button>
              {showMenu && (
                <div className="profile-dropdown" role="menu">
                  <p className="profile-name">{displayName}</p>
                  <p className="profile-email">{user?.email || '-'}</p>
                  <button type="button" className="profile-logout-btn" onClick={logout}>
                    Log out
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>
        <Outlet />
      </main>
    </div>
  )
}

export default Layout
