import { useEffect, useMemo, useState } from 'react'
import { get, patch, post, put } from '../services/api'

const PERMISSIONS = [
  ['PRODUTO_CADASTRAR', 'Cadastrar produtos'],
  ['MOVIMENTACAO_REGISTRAR', 'Registrar movimentações e vendas'],
  ['SOLICITAR_ALTERACAO_PRODUTO', 'Solicitar alteração/exclusão de produtos'],
  ['CONSULTAR_HISTORICO_PROPRIO', 'Consultar histórico próprio'],
]

const emptyForm = () => ({
  nome: '',
  email: '',
  senha: '',
  permissoes: PERMISSIONS.map(([permission]) => permission),
})

export default function Funcionarios() {
  const [funcionarios, setFuncionarios] = useState([])
  const [filtro, setFiltro] = useState('')
  const [statusFiltro, setStatusFiltro] = useState('TODOS')
  const [form, setForm] = useState(emptyForm)
  const [editandoId, setEditandoId] = useState(null)
  const [senhaId, setSenhaId] = useState(null)
  const [novaSenha, setNovaSenha] = useState('')
  const [carregando, setCarregando] = useState(true)
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState('')
  const [mensagem, setMensagem] = useState('')
  const [historicoFuncionario, setHistoricoFuncionario] = useState(null)
  const [historico, setHistorico] = useState([])

  async function carregar() {
    setCarregando(true)
    setErro('')
    try {
      const lista = await get('/usuarios')
      setFuncionarios(Array.isArray(lista) ? lista : [])
    } catch (error) {
      setErro(error.message || 'Não foi possível carregar os funcionários.')
    } finally {
      setCarregando(false)
    }
  }

  useEffect(() => { carregar() }, [])

  const filtrados = useMemo(() => funcionarios.filter((funcionario) => {
    const busca = filtro.trim().toLocaleLowerCase('pt-BR')
    const combinaTexto = !busca
      || funcionario.nome?.toLocaleLowerCase('pt-BR').includes(busca)
      || funcionario.email?.toLocaleLowerCase('pt-BR').includes(busca)
    const combinaStatus = statusFiltro === 'TODOS'
      || (statusFiltro === 'ATIVOS' ? funcionario.ativo : !funcionario.ativo)
    return combinaTexto && combinaStatus
  }), [funcionarios, filtro, statusFiltro])

  function iniciarEdicao(funcionario) {
    setEditandoId(funcionario.id)
    setForm({
      nome: funcionario.nome || '',
      email: funcionario.email || '',
      senha: '',
      permissoes: funcionario.permissoes || [],
    })
    setMensagem('')
  }

  function cancelarEdicao() {
    setEditandoId(null)
    setForm(emptyForm())
  }

  function alternarPermissao(permissao) {
    setForm((atual) => ({
      ...atual,
      permissoes: atual.permissoes.includes(permissao)
        ? atual.permissoes.filter((item) => item !== permissao)
        : [...atual.permissoes, permissao],
    }))
  }

  async function salvar(event) {
    event.preventDefault()
    setEnviando(true)
    setErro('')
    setMensagem('')
    try {
      const payload = {
        nome: form.nome.trim(),
        email: form.email.trim(),
        permissoes: form.permissoes,
      }
      if (editandoId) {
        await put(`/usuarios/${editandoId}`, payload)
        setMensagem('Funcionário atualizado.')
      } else {
        await post('/usuarios', { ...payload, senha: form.senha })
        setMensagem('Funcionário cadastrado.')
      }
      cancelarEdicao()
      await carregar()
    } catch (error) {
      setErro(error.message || 'Não foi possível salvar o funcionário.')
    } finally {
      setEnviando(false)
    }
  }

  async function alterarStatus(funcionario) {
    setErro('')
    try {
      await patch(`/usuarios/${funcionario.id}/status`, { ativo: !funcionario.ativo })
      await carregar()
    } catch (error) {
      setErro(error.message || 'Não foi possível alterar o status da conta.')
    }
  }

  async function redefinirSenha(event) {
    event.preventDefault()
    if (novaSenha.length < 12) {
      setErro('A nova senha deve ter pelo menos 12 caracteres.')
      return
    }

    async function consultarHistorico(funcionario) {
      setHistoricoFuncionario(funcionario)
      setHistorico([])
      try {
        const data = await get(`/atividades?usuarioId=${funcionario.id}`)
        setHistorico(Array.isArray(data) ? data : [])
      } catch (error) {
        setErro(error.message || 'Não foi possível carregar o histórico do funcionário.')
        setHistoricoFuncionario(null)
      }
    }
    setEnviando(true)
    setErro('')
    try {
      await patch(`/usuarios/${senhaId}/senha`, { senha: novaSenha })
      setSenhaId(null)
      setNovaSenha('')
      setMensagem('Senha redefinida. Ela foi armazenada de forma segura e não será exibida novamente.')
    } catch (error) {
      setErro(error.message || 'Não foi possível redefinir a senha.')
    } finally {
      setEnviando(false)
    }
  }

  return (
    <section>
      <div className="space-between mb-12">
        <div>
          <h1>Funcionários</h1>
          <p className="muted">Gerencie contas e permissões dentro dos limites do cargo.</p>
        </div>
      </div>

      {erro && <p role="alert" className="form-notice form-notice-error">{erro}</p>}
      {mensagem && <p role="status" className="form-notice">{mensagem}</p>}

      <form className="card form-card" onSubmit={salvar}>
        <h2>{editandoId ? 'Editar funcionário' : 'Cadastrar funcionário'}</h2>
        <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fit, minmax(210px, 1fr))' }}>
          <div className="field">
            <label htmlFor="funcionario-nome">Nome</label>
            <input id="funcionario-nome" value={form.nome} onChange={(event) => setForm({ ...form, nome: event.target.value })} required />
          </div>
          <div className="field">
            <label htmlFor="funcionario-email">E-mail</label>
            <input id="funcionario-email" type="email" autoComplete="email" value={form.email} onChange={(event) => setForm({ ...form, email: event.target.value })} required />
          </div>
          {!editandoId && (
            <div className="field">
              <label htmlFor="funcionario-senha">Senha inicial (mínimo 12 caracteres)</label>
              <input id="funcionario-senha" type="password" autoComplete="new-password" minLength={12} value={form.senha} onChange={(event) => setForm({ ...form, senha: event.target.value })} required />
            </div>
          )}
        </div>

        <fieldset className="permission-options">
          <legend>Permissões do funcionário</legend>
          {PERMISSIONS.map(([permission, label]) => (
            <label key={permission}>
              <input
                type="checkbox"
                checked={form.permissoes.includes(permission)}
                onChange={() => alternarPermissao(permission)}
              />
              {label}
            </label>
          ))}
          <p className="muted">Acesso financeiro, exclusões, categorias e administração de usuários permanecem exclusivos do administrador.</p>
        </fieldset>

        <div className="space-between">
          {editandoId && <button className="btn btn-secondary" type="button" onClick={cancelarEdicao}>Cancelar edição</button>}
          <button className="btn btn-primary" type="submit" disabled={enviando}>
            {enviando ? 'Salvando...' : editandoId ? 'Salvar alterações' : 'Cadastrar funcionário'}
          </button>
        </div>
      </form>

      <div className="space-between employee-filters">
        <div className="field">
          <label htmlFor="buscar-funcionario">Pesquisar</label>
          <input id="buscar-funcionario" value={filtro} onChange={(event) => setFiltro(event.target.value)} placeholder="Nome ou e-mail" />
        </div>
        <div className="field">
          <label htmlFor="filtrar-status">Status</label>
          <select id="filtrar-status" value={statusFiltro} onChange={(event) => setStatusFiltro(event.target.value)}>
            <option value="TODOS">Todos</option>
            <option value="ATIVOS">Ativos</option>
            <option value="INATIVOS">Desativados</option>
          </select>
        </div>
      </div>

      <div className="table-wrap">
        <table>
          <thead>
            <tr><th>Funcionário</th><th>Status</th><th>Permissões</th><th>Ações</th></tr>
          </thead>
          <tbody>
            {carregando ? (
              <tr><td colSpan="4">Carregando funcionários...</td></tr>
            ) : filtrados.length === 0 ? (
              <tr><td colSpan="4">Nenhum funcionário encontrado.</td></tr>
            ) : filtrados.map((funcionario) => (
              <tr key={funcionario.id}>
                <td><strong>{funcionario.nome}</strong><br /><span className="muted">{funcionario.email}</span></td>
                <td>{funcionario.ativo ? 'Ativo' : 'Desativado'}</td>
                <td>{(funcionario.permissoes || []).map((permission) => PERMISSIONS.find(([key]) => key === permission)?.[1]).filter(Boolean).join(', ') || 'Nenhuma'}</td>
                <td className="employee-actions">
                  <button className="btn btn-secondary" type="button" onClick={() => iniciarEdicao(funcionario)}>Editar</button>
                  <button className="btn btn-secondary" type="button" onClick={() => consultarHistorico(funcionario)}>Histórico</button>
                  <button className="btn btn-secondary" type="button" onClick={() => { setSenhaId(funcionario.id); setNovaSenha('') }}>Redefinir senha</button>
                  <button className={funcionario.ativo ? 'btn btn-danger' : 'btn btn-primary'} type="button" onClick={() => alterarStatus(funcionario)}>
                    {funcionario.ativo ? 'Desativar' : 'Ativar'}
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {senhaId && (
        <div className="modal-backdrop" role="presentation">
          <form className="card password-reset-dialog" onSubmit={redefinirSenha} role="dialog" aria-modal="true" aria-labelledby="password-reset-title">
            <h2 id="password-reset-title">Redefinir senha</h2>
            <p className="muted">A senha será armazenada como hash e não será exibida depois de salva.</p>
            <label htmlFor="nova-senha">Nova senha (mínimo 12 caracteres)</label>
            <input id="nova-senha" type="password" autoComplete="new-password" minLength={12} value={novaSenha} onChange={(event) => setNovaSenha(event.target.value)} required />
            <div className="space-between">
              <button className="btn btn-secondary" type="button" onClick={() => setSenhaId(null)}>Cancelar</button>
              <button className="btn btn-primary" type="submit" disabled={enviando}>Redefinir</button>
            </div>
          </form>
        </div>
      )}

      {historicoFuncionario && (
        <div className="modal-backdrop" role="presentation">
          <section className="card employee-history-dialog" role="dialog" aria-modal="true" aria-labelledby="employee-history-title">
            <div className="space-between"><h2 id="employee-history-title">Histórico de {historicoFuncionario.nome}</h2><button className="btn btn-secondary" type="button" onClick={() => setHistoricoFuncionario(null)}>Fechar</button></div>
            <div className="table-wrap">
              <table><thead><tr><th>Data</th><th>Operação</th><th>Registro</th><th>Descrição</th></tr></thead>
                <tbody>{historico.length === 0 ? <tr><td colSpan="4">Nenhuma atividade registrada.</td></tr> : historico.map((activity) => (
                  <tr key={activity.id}><td>{activity.dataHora ? new Date(activity.dataHora).toLocaleString('pt-BR') : '—'}</td><td>{activity.operacao}</td><td>{activity.registroTipo} {activity.registroId ? `#${activity.registroId}` : ''}</td><td>{activity.descricao}</td></tr>
                ))}</tbody>
              </table>
            </div>
          </section>
        </div>
      )}
    </section>
  )
}
