import { lazy, Suspense, useEffect, useState } from 'react'
import { Routes, Route, NavLink, Link, useNavigate, Navigate } from 'react-router-dom'
import './senac-theme.css'
import NotificationButton from './components/NotificationButton.jsx'
import * as auth from './services/auth'

const Dashboard = lazy(() => import('./pages/DashboardModern.jsx'))
const Graficos = lazy(() => import('./pages/Graficos.jsx'))
const Produtos = lazy(() => import('./pages/Produtos.jsx'))
const FormProduto = lazy(() => import('./pages/FormProduto.jsx'))
const Categorias = lazy(() => import('./pages/Categorias.jsx'))
const Movimentacoes = lazy(() => import('./pages/Movimentacoes.jsx'))
const ResultadoFinanceiroResumo = lazy(() => import('./pages/ResultadoFinanceiroResumo.jsx'))
const LoginPage = lazy(() => import('./pages/LoginPage.jsx'))
const Funcionarios = lazy(() => import('./pages/Funcionarios.jsx'))
const Solicitacoes = lazy(() => import('./pages/Solicitacoes.jsx'))
const Atividades = lazy(() => import('./pages/Atividades.jsx'))
const Perfil = lazy(() => import('./pages/Perfil.jsx'))
const ConfiguracoesSistema = lazy(() => import('./pages/ConfiguracoesSistema.jsx'))

function initials(name) {
  return name?.trim()?.split(/\s+/).slice(0, 2).map((part) => part[0]).join('').toUpperCase() || 'EM'
}

function App() {
  const navigate = useNavigate()
  const [menuOpen, setMenuOpen] = useState(false)
  const [search, setSearch] = useState('')
  const [user, setUser] = useState(() => auth.getUser())
  const [isAuth, setIsAuth] = useState(false)
  const [sessionReady, setSessionReady] = useState(false)
  const [darkMode, setDarkMode] = useState(() => localStorage.getItem('tema') === 'dark')

  const isAdmin = user?.perfil === 'ADMIN'

  const hasPermission = (permission) =>
    isAdmin || user?.permissoes?.includes(permission)

  const links = [
    { to: '/', label: 'Dashboard', icon: '⌂', end: true },
    { to: '/produtos', label: 'Produtos', icon: '▣' },
    { to: '/categorias', label: 'Categorias', icon: '▤' },
    { to: '/perfil', label: 'Meu perfil', icon: '◉' },

    ...(hasPermission('MOVIMENTACAO_REGISTRAR')
      ? [{ to: '/movimentacoes', label: 'Movimentações', icon: '↕' }]
      : []),

    ...(isAdmin ? [
      { to: '/graficos', label: 'Relatórios', icon: '▥' },
      { to: '/funcionarios', label: 'Funcionários', icon: '♙' },
      { to: '/solicitacoes', label: 'Solicitações', icon: '✓' },
      { to: '/configuracoes', label: 'Configurações', icon: '⚙' },
    ] : []),

    ...(!isAdmin && user?.permissoes?.includes('SOLICITAR_ALTERACAO_PRODUTO')
      ? [{ to: '/solicitacoes', label: 'Minhas solicitações', icon: '✓' }]
      : []),

    ...(hasPermission('CONSULTAR_HISTORICO_PROPRIO')
      ? [{ to: '/atividades', label: isAdmin ? 'Histórico' : 'Meu histórico', icon: '◷' }]
      : []),
  ]

  useEffect(() => {
    document.body.setAttribute('data-theme', darkMode ? 'dark' : 'light')
    localStorage.setItem('tema', darkMode ? 'dark' : 'light')
  }, [darkMode])

  useEffect(() => {
    let active = true
    auth.currentUser()
      .then((current) => {
        if (active) {
          setUser(current)
          setIsAuth(true)
        }
      })
      .catch(() => {
        if (active) {
          auth.clearUser()
          setUser(null)
          setIsAuth(false)
        }
      })
      .finally(() => {
        if (active) setSessionReady(true)
      })

    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    function establishSession() {
      setUser(auth.getUser())
      setIsAuth(true)
      setSessionReady(true)
    }

    function expireSession() {
      auth.clearUser()
      setUser(null)
      setIsAuth(false)
      setSessionReady(true)
      navigate('/login', { replace: true })
    }

    window.addEventListener('auth:authenticated', establishSession)
    window.addEventListener('auth:expired', expireSession)

    return () => {
      window.removeEventListener('auth:authenticated', establishSession)
      window.removeEventListener('auth:expired', expireSession)
    }
  }, [navigate])

  function pesquisar(event) {
    const valor = event.target.value

    setSearch(valor)

    navigate(
      valor.trim()
        ? `/produtos?busca=${encodeURIComponent(valor)}`
        : '/produtos'
    )
  }

  if (!sessionReady) {
    return (
      <main className="session-loading" role="status">
        Validando sua sessão...
      </main>
    )
  }

  if (!isAuth) {
    return (
      <div className="login-shell">
        <Suspense fallback={<div className="session-loading" role="status">Carregando...</div>}>
        <Routes>
          <Route path="/login" element={
            <LoginPage
              darkMode={darkMode}
              onToggleTheme={() => setDarkMode((current) => !current)}
            />
          } />
          <Route path="*" element={<Navigate to="/login" replace />} />
        </Routes>
        </Suspense>
      </div>
    )
  }

  const podeCadastrarProduto = hasPermission('PRODUTO_CADASTRAR')

  const podeAcessarEdicao = hasPermission(
    'SOLICITAR_ALTERACAO_PRODUTO'
  )

  return (
    <div className="app-shell">

      <button
        className="mobile-menu-toggle"
        onClick={() => setMenuOpen(!menuOpen)}
        aria-label="Abrir menu"
      >
        ☰
      </button>

      <aside className={`sidebar ${menuOpen ? 'sidebar-open' : ''}`}>

        <Link
          to="/"
          className="brand"
          onClick={() => setMenuOpen(false)}
        >
          <span className="brand-mark">
            <svg
              viewBox="0 0 64 64"
              width="30"
              height="30"
              aria-hidden="true"
              fill="none"
              stroke="currentColor"
              strokeWidth="4"
              strokeLinejoin="round"
              strokeLinecap="round"
            >
              <path d="M8 21 31.5 8 56 20.5v27L32 59 8 46V21Z" />
              <path d="m8.5 20.5 23.5 13 24-13M32 34v24M20 14.5l24 13v14" />
            </svg>
          </span>

          <span className="brand-copy">
            Estoque<small>Master</small>
          </span>
        </Link>

        <nav className="sidebar-nav">
          {links.map(({ to, label, icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              onClick={() => setMenuOpen(false)}
              className={({ isActive }) =>
                `nav-link ${isActive ? 'active' : ''}`
              }
            >
              <span className="nav-icon">{icon}</span>
              {label}
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-profile">
          <div className="avatar">
            {initials(user?.nome)}
          </div>

          <div>
            <strong>{user?.nome || 'Usuário'}</strong>

            <small>
              {isAdmin ? (user?.nomeEmpresa || 'Administrador') : 'Funcionário'}
            </small>
          </div>
        </div>

        <button
          className="logout-button"
          type="button"
          onClick={() => {
            auth.logout()
            setUser(null)
            setIsAuth(false)
            navigate('/login', { replace: true })
          }}
        >
          <span>↪</span>Sair
        </button>

      </aside>

      {menuOpen && (
        <button
          className="sidebar-scrim"
          onClick={() => setMenuOpen(false)}
          aria-label="Fechar menu"
        />
      )}

      <main className="main-area">

        <header className="topbar">

          <div className="global-search">
            <span>⌕</span>

            <input
              aria-label="Buscar"
              placeholder="Buscar produtos, categorias..."
              value={search}
              onChange={pesquisar}
            />
          </div>

          <div className="topbar-user">

            <button
              className="theme-toggle"
              type="button"
              onClick={() => setDarkMode((current) => !current)}
              aria-label={
                darkMode
                  ? 'Ativar modo claro'
                  : 'Ativar modo escuro'
              }
              title={darkMode ? 'Modo claro' : 'Modo escuro'}
            >
              {darkMode ? '☀️' : '🌙'}
            </button>

            <NotificationButton />

            <div className="avatar avatar-small">
              {initials(user?.nome)}
            </div>

            <span>
              {user?.nome || 'Usuário'} ·{' '}
              {isAdmin ? (user?.nomeEmpresa || 'Administrador') : 'Funcionário'}
            </span>

          </div>
        </header>

        <div className="page-content">

          <Suspense fallback={<div className="session-loading" role="status">Carregando...</div>}>
          <Routes>

            <Route
              path="/"
              element={
                <>
                  <Dashboard user={user} />
                  {isAdmin && <ResultadoFinanceiroResumo />}
                </>
              }
            />

            <Route
              path="/graficos"
              element={
                isAdmin
                  ? <Graficos />
                  : <Navigate to="/" replace />
              }
            />

            <Route
              path="/produtos"
              element={<Produtos user={user} />}
            />

            <Route
              path="/produtos/novo"
              element={
                podeCadastrarProduto
                  ? <FormProduto user={user} />
                  : <Navigate to="/produtos" replace />
              }
            />

            <Route
              path="/produtos/:id/editar"
              element={
                podeAcessarEdicao
                  ? <FormProduto user={user} />
                  : <Navigate to="/produtos" replace />
              }
            />

            <Route
              path="/categorias"
              element={<Categorias user={user} />}
            />

            <Route
              path="/movimentacoes"
              element={
                hasPermission('MOVIMENTACAO_REGISTRAR')
                  ? <Movimentacoes user={user} />
                  : <Navigate to="/" replace />
              }
            />

            <Route
              path="/funcionarios"
              element={
                isAdmin
                  ? <Funcionarios />
                  : <Navigate to="/" replace />
              }
            />

            <Route
              path="/configuracoes"
              element={
                isAdmin
                  ? <ConfiguracoesSistema />
                  : <Navigate to="/" replace />
              }
            />

            <Route
              path="/solicitacoes"
              element={
                hasPermission('SOLICITAR_ALTERACAO_PRODUTO')
                  ? <Solicitacoes user={user} />
                  : <Navigate to="/" replace />
              }
            />

            <Route
              path="/atividades"
              element={
                hasPermission('CONSULTAR_HISTORICO_PROPRIO')
                  ? <Atividades />
                  : <Navigate to="/" replace />
              }
            />

            <Route
              path="/perfil"
              element={
                <Perfil
                  user={user}
                  onUserUpdate={setUser}
                />
              }
            />

            <Route
              path="*"
              element={<Navigate to="/" replace />}
            />

          </Routes>
          </Suspense>

        </div>
      </main>
    </div>
  )
}

export default App
