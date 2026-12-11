import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import * as auth from '../services/auth'

function BoxIcon() {
  return <svg viewBox="0 0 64 64" aria-hidden="true"><path d="M8 21 31.5 8 56 20.5v27L32 59 8 46V21Z"/><path d="m8.5 20.5 23.5 13 24-13M32 34v24M20 14.5l24 13v14"/></svg>
}
function MailIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="18" height="14" rx="2"/><path d="m4 7 8 6 8-6"/></svg> }
function LockIcon() { return <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="5" y="10" width="14" height="11" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3m-4 5v2"/></svg> }
function EyeIcon({ hidden }) { return <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2.5 12s3.2-6 9.5-6 9.5 6 9.5 6-3.2 6-9.5 6-9.5-6-9.5-6Z"/><circle cx="12" cy="12" r="2.7"/>{hidden && <path d="m4 4 16 16"/>}</svg> }
function StockIllustration() {
  return <svg className="stock-illustration" viewBox="0 0 700 440" role="img" aria-label="Prateleiras organizadas com indicadores visuais de estoque">
    <defs>
      <linearGradient id="warehouse-panel" x1="0" x2="1" y1="0" y2="1">
        <stop offset="0" stopColor="#fff" stopOpacity=".98" />
        <stop offset="1" stopColor="#e8f2ec" stopOpacity=".94" />
      </linearGradient>
      <linearGradient id="warehouse-floor" x1="0" x2="1" y1="0" y2="0">
        <stop offset="0" stopColor="#a8cdb5" stopOpacity=".04" />
        <stop offset="1" stopColor="#a8cdb5" stopOpacity=".28" />
      </linearGradient>
      <filter id="warehouse-shadow" x="-20%" y="-20%" width="140%" height="150%">
        <feDropShadow dx="0" dy="18" stdDeviation="18" floodColor="#071f16" floodOpacity=".24" />
      </filter>
    </defs>
    <path className="illustration-floor" d="m64 363 303-141 268 141-303 58z" />
    <path className="illustration-structure" d="M85 80v265m264-265v265M85 160h264M85 247h264M85 334h264M112 80l237 80M112 160l237 87M112 247l237 87" />
    <path className="illustration-structure-light" d="M111 83v250m66-250v250m66-250v250m66-250v250" />
    <g className="illustration-product">
      <path d="M126 119h27v9c0 5 7 8 7 15v14h-41v-14c0-7 7-10 7-15z" />
      <path d="M183 118h31v39h-31zM191 108h15v10h-15z" />
      <path d="M257 111h27v10h7v36h-41v-36h7z" />
      <path d="M121 194h35v38h-35zM130 185h17v9h-17z" />
      <path d="M194 194h24v10c0 4 6 8 6 14v14h-36v-14c0-6 6-10 6-14z" />
      <path d="M272 194h30v38h-30zM280 184h14v10h-14z" />
      <path d="M137 280h26v12c0 5 6 8 6 14v15h-38v-15c0-6 6-9 6-14z" />
      <path d="M207 282h31v39h-31zM215 272h15v10h-15z" />
      <path d="M278 282h27v9c0 5 7 9 7 15v15h-41v-15c0-6 7-10 7-15z" />
    </g>
    <g className="illustration-product-detail">
      <path d="M127 139h25M190 136h17M260 136h25M126 210h25M198 215h18M277 210h20M140 298h20M215 297h16M281 298h21" />
    </g>
    <g filter="url(#warehouse-shadow)">
      <rect className="illustration-dashboard" x="346" y="72" width="286" height="238" rx="19" />
      <path className="illustration-dashboard-line" d="M372 117h234M372 176h234M372 235h234" />
      <rect className="illustration-bar-soft" x="382" y="192" width="26" height="59" rx="7" />
      <rect className="illustration-bar" x="421" y="165" width="26" height="86" rx="7" />
      <rect className="illustration-bar-soft" x="460" y="180" width="26" height="71" rx="7" />
      <rect className="illustration-bar" x="499" y="137" width="26" height="114" rx="7" />
      <rect className="illustration-bar-soft" x="538" y="151" width="26" height="100" rx="7" />
      <path className="illustration-trend" d="m383 153 49-20 45 12 47-37 47 15" />
      <circle className="illustration-trend-point" cx="571" cy="123" r="6" />
      <rect className="illustration-key" x="372" y="274" width="105" height="10" rx="5" />
      <rect className="illustration-key-soft" x="489" y="274" width="84" height="10" rx="5" />
    </g>
    <circle className="illustration-accent" cx="600" cy="55" r="5" />
    <path className="illustration-spark" d="M71 71v18m-9-9h18" />
  </svg>
}

export default function LoginPage({ darkMode, onToggleTheme }) {
  const [cadastro, setCadastro] = useState(false)
  const [nome, setNome] = useState('')
  const [empresa, setEmpresa] = useState('')
  const [confirmacao, setConfirmacao] = useState('')
  const [mostrarCadastroSenha, setMostrarCadastroSenha] = useState(false)
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  const [senhaVisivel, setSenhaVisivel] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [success, setSuccess] = useState(null)
  const navigate = useNavigate()

  async function submit(e) {
    e.preventDefault()
    setError(null)
    setSuccess(null)
    const em = (email || '').trim()
    if (!em) return setError('Informe o e-mail.')
    setLoading(true)
    try {
      const res = await auth.login(em, senha)
      if (res?.user) navigate('/')
      else setError('E-mail ou senha inválidos.')
    } catch (err) {
      if (err.status === 429) setError(err.message || 'Muitas tentativas de acesso. Aguarde alguns minutos e tente novamente.')
      else if (err.status === 401) setError(err.message || 'E-mail ou senha inválidos.')
      else setError('Não foi possível conectar ao servidor.')
    } finally { setLoading(false) }
  }

  async function submitCadastro(e) {
    e.preventDefault()
    setError(null)
    if (!nome.trim() || !empresa.trim() || !email.trim()) return setError('Preencha todos os campos.')
    if (senha.length < 12) return setError('A senha precisa ter pelo menos 12 caracteres.')
    if (senha !== confirmacao) return setError('As senhas não coincidem.')
    setLoading(true)
    try {
      const result = await auth.registerAdministrator({ nome, nomeEmpresa: empresa, email, senha, confirmarSenha: confirmacao })
      setCadastro(false)
      setSenha('')
      setConfirmacao('')
      setError(null)
      setSuccess(result?.message || 'Cadastro processado. Se o e-mail já estiver cadastrado, entre na conta existente.')
    } catch (err) {
      setError(err.status === 429
        ? (err.message || 'Limite de cadastros atingido. Aguarde uma hora e tente novamente.')
        : (err.message || 'Não foi possível processar o cadastro.'))
    } finally { setLoading(false) }
  }

  return <main className="login-page">
    <button
      className="theme-toggle login-theme-toggle"
      type="button"
      onClick={onToggleTheme}
      aria-label={darkMode ? 'Ativar modo claro' : 'Ativar modo escuro'}
      title={darkMode ? 'Modo claro' : 'Modo escuro'}
    >
      {darkMode
        ? <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="4" /><path d="M12 2v2m0 16v2M4.93 4.93l1.42 1.42m11.3 11.3 1.42 1.42M2 12h2m16 0h2M4.93 19.07l1.42-1.42m11.3-11.3 1.42-1.42" /></svg>
        : <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20.4 15.5A8.5 8.5 0 0 1 8.5 3.6 8.5 8.5 0 1 0 20.4 15.5Z" /></svg>}
    </button>
    <aside className="login-story">
      <div className="login-story-content">
        <div className="login-brand">
          <div className="login-brand-icon"><BoxIcon /></div>
          <span>Estoque <strong>Master</strong></span>
        </div>
        <div className="login-story-copy">
          <p className="login-eyebrow">GESTÃO CLARA. ESTOQUE SOB CONTROLE.</p>
          <h1>Controle seu estoque. Simplifique sua gestão.</h1>
          <p className="login-story-description">Produtos, movimentações e relatórios reunidos em uma experiência simples para o dia a dia.</p>
        </div>
        <StockIllustration />
      </div>
    </aside>
    <section className="login-panel" aria-labelledby="login-title">
      <div className={`login-card${cadastro ? ' login-card-register' : ''}`}>
        <div className="login-form-heading">
          <h2 id="login-title">{cadastro ? 'Criar conta de administrador' : 'Bem-vindo de volta!'}</h2>
          <p className="login-subtitle">{cadastro ? 'Crie sua empresa e comece a organizar o estoque.' : 'Entre na sua conta para continuar.'}</p>
        </div>
        <form onSubmit={cadastro ? submitCadastro : submit}>
          {cadastro && <>
            <div className="login-field"><label htmlFor="register-name">Nome completo</label><div className="login-input-wrap"><input id="register-name" required maxLength={120} autoComplete="name" value={nome} onChange={e => setNome(e.target.value)} placeholder="Seu nome completo" /></div></div>
            <div className="login-field"><label htmlFor="register-company">Nome da empresa</label><div className="login-input-wrap"><input id="register-company" required maxLength={120} autoComplete="organization" value={empresa} onChange={e => setEmpresa(e.target.value)} placeholder="Sua empresa" /></div></div>
          </>}
          <div className="login-field">
            <label htmlFor="login-email">E-mail</label>
            <div className="login-input-wrap"><MailIcon /><input id="login-email" type="email" autoComplete="username" value={email} onChange={e => setEmail(e.target.value)} placeholder="seu@email.com" /></div>
          </div>
          <div className="login-field">
            <label htmlFor="login-password">Senha</label>
            <div className="login-input-wrap"><LockIcon /><input id="login-password" type={(cadastro ? mostrarCadastroSenha : senhaVisivel) ? 'text' : 'password'} autoComplete={cadastro ? 'new-password' : 'current-password'} minLength={cadastro ? 12 : undefined} maxLength={72} value={senha} onChange={e => setSenha(e.target.value)} placeholder="Digite sua senha" /><button className="password-toggle" type="button" onClick={() => cadastro ? setMostrarCadastroSenha(!mostrarCadastroSenha) : setSenhaVisivel(!senhaVisivel)} aria-label={(cadastro ? mostrarCadastroSenha : senhaVisivel) ? 'Ocultar senha' : 'Mostrar senha'} aria-pressed={cadastro ? mostrarCadastroSenha : senhaVisivel}><EyeIcon hidden={cadastro ? mostrarCadastroSenha : senhaVisivel} /></button></div>
          </div>
          {cadastro && <div className="login-field"><label htmlFor="register-confirm">Confirme a senha</label><div className="login-input-wrap"><LockIcon /><input id="register-confirm" type={mostrarCadastroSenha ? 'text' : 'password'} required minLength={12} maxLength={72} autoComplete="new-password" value={confirmacao} onChange={e => setConfirmacao(e.target.value)} placeholder="Digite a senha novamente" /></div></div>}
          {error && <div className="login-error" role="alert">{error}</div>}
          {success && <div className="login-success" role="status">{success}</div>}
          <button className="login-submit" type="submit" disabled={loading} aria-busy={loading}>
            {loading && <span className="login-spinner" aria-hidden="true" />}
            {loading ? (cadastro ? 'Criando conta...' : 'Entrando...') : (cadastro ? 'Criar conta' : 'Entrar')}
          </button>
        </form>
        <button type="button" className="login-register-link" onClick={() => { setCadastro(!cadastro); setError(null); setSuccess(null); setSenha(''); setConfirmacao('') }}>
          {cadastro ? 'Já tem uma conta? Entrar' : 'Criar conta de administrador'}
        </button>
        <p className="login-security"><LockIcon /> Acesso seguro ao sistema</p>
      </div>
    </section>
  </main>
}
