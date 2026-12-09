import { useState } from 'react'
import * as auth from '../services/auth'

export default function Perfil({ user, onUserUpdate }) {
  const [nome, setNome] = useState(user?.nome || '')
  const [email, setEmail] = useState(user?.email || '')
  const [senha, setSenha] = useState('')
  const [mensagem, setMensagem] = useState('')
  const [erro, setErro] = useState('')
  const [enviando, setEnviando] = useState(false)

  async function salvar(event) {
    event.preventDefault()
    setErro('')
    setMensagem('')
    if (senha && senha.length < 12) {
      setErro('A nova senha deve ter pelo menos 12 caracteres.')
      return
    }
    setEnviando(true)
    try {
      const updated = await auth.updateProfile({ nome: nome.trim(), email: email.trim(), senha: senha || null })
      onUserUpdate(updated)
      setSenha('')
      setMensagem('Perfil atualizado.')
    } catch (error) {
      setErro(error.message || 'Não foi possível atualizar o perfil.')
    } finally {
      setEnviando(false)
    }
  }

  return (
    <section>
      <h1>Meu perfil</h1>
      <p className="muted">Cargo: {user?.perfil === 'ADMIN' ? 'Administrador' : 'Funcionário'}</p>
      {erro && <p className="form-notice form-notice-error" role="alert">{erro}</p>}
      {mensagem && <p className="form-notice" role="status">{mensagem}</p>}
      <form className="card form-card profile-form" onSubmit={salvar}>
        <div className="field"><label htmlFor="profile-name">Nome</label><input id="profile-name" value={nome} onChange={(event) => setNome(event.target.value)} required /></div>
        <div className="field"><label htmlFor="profile-email">E-mail</label><input id="profile-email" type="email" autoComplete="email" value={email} onChange={(event) => setEmail(event.target.value)} required /></div>
        <div className="field"><label htmlFor="profile-password">Nova senha (opcional, mínimo 12 caracteres)</label><input id="profile-password" type="password" autoComplete="new-password" minLength={12} value={senha} onChange={(event) => setSenha(event.target.value)} /></div>
        <button className="btn btn-primary" type="submit" disabled={enviando}>{enviando ? 'Salvando...' : 'Salvar perfil'}</button>
      </form>
    </section>
  )
}
