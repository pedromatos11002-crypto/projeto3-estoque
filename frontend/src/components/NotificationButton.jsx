import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { get, patch } from '../services/api'

export default function NotificationButton() {
  const [aberta, setAberta] = useState(false)
  const [notificacoes, setNotificacoes] = useState([])
  const [erro, setErro] = useState('')

  useEffect(() => {
    get('/notificacoes')
      .then((data) => setNotificacoes(Array.isArray(data) ? data : []))
      .catch((error) => setErro(error.message || 'Não foi possível carregar notificações.'))
  }, [aberta])

  const naoLidas = notificacoes.filter((item) => !item.lida).length

  async function marcarLida(item) {
    if (item.id && !item.lida) {
      try {
        await patch(`/notificacoes/${item.id}/lida`, {})
      } catch (error) {
        setErro(error.message || 'Não foi possível atualizar a notificação.')
      }
    }
    setNotificacoes((current) => current.map((notification) => notification.id === item.id ? { ...notification, lida: true } : notification))
  }

  return (
    <div className="notification-container">
      <button className="notification" aria-label={`Notificações${naoLidas ? `, ${naoLidas} não lidas` : ''}`} aria-expanded={aberta} onClick={() => setAberta((value) => !value)}>
        ♧{naoLidas > 0 && <i />}
      </button>
      {aberta && (
        <section className="notification-panel" aria-label="Notificações recentes">
          <div className="space-between"><strong>Notificações</strong><button type="button" className="notification-close" onClick={() => setAberta(false)} aria-label="Fechar notificações">×</button></div>
          {erro && <p role="alert" className="form-notice-error">{erro}</p>}
          {notificacoes.length === 0 ? <p className="muted">Nenhuma notificação.</p> : (
            <ul>{notificacoes.slice(0, 20).map((item, index) => (
              <li key={item.id ?? `${item.tipo}-${item.registroId ?? index}`} className={item.lida ? '' : 'notification-unread'}>
                <Link to={item.rota || '/'} onClick={() => { marcarLida(item); setAberta(false) }}>
                  <strong>{item.titulo}</strong><span>{item.descricao}</span>
                  <small>{item.dataHora ? new Date(item.dataHora).toLocaleString('pt-BR') : ''}</small>
                </Link>
              </li>
            ))}</ul>
          )}
        </section>
      )}
    </div>
  )
}
