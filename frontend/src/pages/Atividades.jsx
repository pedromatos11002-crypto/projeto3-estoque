import { useEffect, useState } from 'react'
import { get } from '../services/api'

export default function Atividades() {
  const [atividades, setAtividades] = useState([])
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState('')

  useEffect(() => {
    get('/atividades')
      .then((data) => setAtividades(Array.isArray(data) ? data : []))
      .catch((error) => setErro(error.message || 'Não foi possível carregar o histórico.'))
      .finally(() => setCarregando(false))
  }, [])

  return (
    <section>
      <h1>Histórico de atividades</h1>
      <p className="muted">Registros de auditoria são somente leitura.</p>
      {erro && <p className="form-notice form-notice-error" role="alert">{erro}</p>}
      <div className="table-wrap">
        <table>
          <thead><tr><th>Data e horário</th><th>Usuário</th><th>Cargo</th><th>Operação</th><th>Registro</th><th>Descrição</th></tr></thead>
          <tbody>
            {carregando ? <tr><td colSpan="6">Carregando histórico...</td></tr> : atividades.length === 0 ? <tr><td colSpan="6">Nenhuma atividade registrada.</td></tr> : atividades.map((activity) => (
              <tr key={activity.id}>
                <td>{activity.dataHora ? new Date(activity.dataHora).toLocaleString('pt-BR') : '—'}</td>
                <td>{activity.nomeUsuario}</td><td>{activity.perfil}</td><td>{activity.operacao}</td>
                <td>{activity.registroTipo}{activity.registroId ? ` #${activity.registroId}` : ''}</td><td>{activity.descricao}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  )
}
