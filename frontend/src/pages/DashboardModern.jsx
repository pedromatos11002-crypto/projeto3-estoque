import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { get } from '../services/api'

const palette = ['#0aa66d', '#398ced', '#f5a21a', '#8650cb']
const iconFor = (name = '') => /papel|caderno/i.test(name) ? '📒' : /caneta|lapis|borracha/i.test(name) ? '✏️' : /notebook|computador/i.test(name) ? '💻' : /mouse/i.test(name) ? '🖱️' : /teclado/i.test(name) ? '⌨️' : '📦'

function MovementChart({ movements }) {
  const periods = useMemo(() => {
    const list = Array.from({ length: 7 }, (_, index) => {
      const date = new Date()
      date.setDate(1)
      date.setMonth(date.getMonth() - 6 + index)
      return {
        key: `${date.getFullYear()}-${date.getMonth()}`,
        label: date.toLocaleDateString('pt-BR', { month: 'short' }),
        entrada: 0,
        saida: 0,
      }
    })
    movements.forEach((movement) => {
      const date = new Date(movement.data)
      if (Number.isNaN(date.getTime())) return
      const period = list.find((item) => item.key === `${date.getFullYear()}-${date.getMonth()}`)
      if (period) period[movement.tipo === 'ENTRADA' ? 'entrada' : 'saida'] += Number(movement.quantidade) || 0
    })
    return list
  }, [movements])
  const max = Math.max(1, ...periods.flatMap((period) => [period.entrada, period.saida]))
  const points = (key) => periods.map((period, index) => `${28 + index * 78},${150 - (period[key] / max) * 112}`).join(' ')
  if (!movements.length) return <div className="chart-empty">Nenhuma movimentação registrada ainda.</div>
  return (
    <div className="stock-chart">
      <div className="chart-legend"><span><i className="green-dot" />Entradas</span><span><i className="orange-dot" />Saídas</span></div>
      <svg viewBox="0 0 500 185" role="img" aria-label="Gráfico de entradas e saídas">
        {[38, 75, 112, 149].map((y, index) => <g key={y}><line x1="28" x2="492" y1={y} y2={y} stroke="#edf2ef" /><text x="4" y={y + 4} fill="#81939a" fontSize="9">{Math.round((3 - index) * max / 3)}</text></g>)}
        <polyline points={points('entrada')} fill="none" stroke="#0aaa6d" strokeWidth="2.3" strokeLinejoin="round" strokeLinecap="round" />
        <polyline points={points('saida')} fill="none" stroke="#f4a019" strokeWidth="2.3" strokeLinejoin="round" strokeLinecap="round" />
        {periods.map((period, index) => <text key={period.key} x={22 + index * 78} y="174" fill="#81939a" fontSize="8">{period.label}</text>)}
      </svg>
    </div>
  )
}

export default function Dashboard({ user }) {
  const [produtos, setProdutos] = useState([])
  const [categorias, setCategorias] = useState([])
  const [movimentacoes, setMovimentacoes] = useState([])
  const [solicitacoes, setSolicitacoes] = useState([])
  const [atividades, setAtividades] = useState([])
  const [erro, setErro] = useState('')
  const isAdmin = user?.perfil === 'ADMIN'

  useEffect(() => {
    let active = true
    const historyAllowed = isAdmin || user?.permissoes?.includes('CONSULTAR_HISTORICO_PROPRIO')
    Promise.all([
      get('/produtos'),
      get('/categorias'),
      historyAllowed ? get('/movimentacoes') : Promise.resolve([]),
      isAdmin ? get('/solicitacoes-produto') : Promise.resolve([]),
      isAdmin ? get('/atividades') : Promise.resolve([]),
    ])
      .then(([products, categories, movements, requests, activities]) => {
        if (!active) return
        setProdutos(Array.isArray(products) ? products : [])
        setCategorias(Array.isArray(categories) ? categories : [])
        setMovimentacoes(Array.isArray(movements) ? movements : [])
        setSolicitacoes(Array.isArray(requests) ? requests : [])
        setAtividades(Array.isArray(activities) ? activities : [])
      })
      .catch((error) => { if (active) setErro(error.message || 'Não foi possível carregar os indicadores.') })
    return () => { active = false }
  }, [isAdmin, user?.permissoes])

  const baixos = produtos.filter((product) => Number(product.quantidadeEstoque || 0) <= Number(product.estoqueMinimo || 0))
  const recentMovements = [...movimentacoes].sort((a, b) => new Date(b.data || 0) - new Date(a.data || 0)).slice(0, 5)
  const totalEstoque = isAdmin
    ? produtos.reduce((sum, product) => sum + (Number(product.precoUnitario) || 0) * (Number(product.quantidadeEstoque) || 0), 0)
    : null
  const cards = [
    { label: 'Total de produtos', value: produtos.length, icon: '◇', color: palette[0] },
    { label: 'Categorias disponíveis', value: categorias.length, icon: '▦', color: palette[1] },
    { label: 'Produtos com estoque baixo', value: baixos.length, icon: '△', color: palette[2] },
    ...(isAdmin ? [{ label: 'Valor de venda em estoque', value: totalEstoque.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' }), icon: '$', color: palette[3] }] : [
      { label: 'Movimentações recentes', value: movimentacoes.length, icon: '↕', color: palette[3] },
    ]),
  ]

  return (
    <div className="dashboard">
      <section className="welcome-banner">
        <div className="welcome-copy">
          <h1>Olá, {user?.nome || 'usuário'}!</h1>
          <p>{isAdmin ? 'Resumo operacional e financeiro do estoque.' : 'Resumo operacional do estoque para o seu turno.'}</p>
          <span className="healthy-pill">● {baixos.length ? `${baixos.length} produto(s) precisam de reposição.` : 'Nenhum alerta de estoque baixo.'}</span>
        </div>
        <div className="warehouse-art" aria-hidden="true"><div className="plant">❧</div><div className="shelf">{Array.from({ length: 8 }, (_, index) => <i key={index} />)}</div></div>
      </section>

      {erro && <p className="form-notice form-notice-error" role="alert">{erro}</p>}

      <section className="grid dashboard-cards">
        {cards.map((card) => (
          <article className="card dashboard-card modern-stat" key={card.label}>
            <div className="stat-icon" style={{ '--accent': card.color }}>{card.icon}</div>
            <div className="stat-copy"><div className="card-title">{card.label}</div><div className="stat dashboard-value">{card.value}</div></div>
            <span className="sparkline" style={{ '--accent': card.color }}>⌁</span>
          </article>
        ))}
      </section>

      {!isAdmin && (
        <section className="dashboard-shortcuts">
          <Link className="btn btn-primary" to="/movimentacoes">Registrar movimentação ou venda</Link>
          <Link className="btn btn-secondary" to="/produtos/novo">Cadastrar produto</Link>
        </section>
      )}

      <section className="dashboard-lower">
        <article className="card chart-card">
          <div className="section-title"><h2>Movimentações do estoque</h2></div>
          <MovementChart movements={movimentacoes} />
        </article>
        <article className="card low-stock-card">
          <div className="section-title"><h2>Produtos com estoque baixo</h2><Link to="/produtos">Ver todos →</Link></div>
          {baixos.length === 0 ? <div className="dashboard-empty">Nenhum produto precisa de reposição.</div> : (
            <div className="compact-list">{baixos.slice(0, 5).map((product) => (
              <div className="compact-row" key={product.id}>
                <span className="product-thumb">{iconFor(product.nome)}</span><strong>{product.nome}</strong>
                <span>{product.quantidadeEstoque ?? 0}</span><span>{product.estoqueMinimo ?? 0}</span>
              </div>
            ))}</div>
          )}
        </article>
      </section>

      <section className="card dashboard-recent">
        <div className="section-title"><h2>Movimentações recentes</h2><Link to="/movimentacoes">Ver histórico →</Link></div>
        {recentMovements.length === 0 ? <p className="muted">Ainda não há movimentações.</p> : (
          <div className="table-wrap">
            <table><thead><tr><th>Produto</th><th>Tipo</th><th>Quantidade</th><th>Data</th></tr></thead>
              <tbody>{recentMovements.map((movement) => <tr key={movement.id}>
                <td>{movement.nomeProdutoSnapshot || `Produto ${movement.produtoId}`}</td>
                <td>{movement.motivo || movement.tipo}</td><td>{movement.quantidade}</td>
                <td>{movement.data ? new Date(movement.data).toLocaleString('pt-BR') : '—'}</td>
              </tr>)}</tbody>
            </table>
          </div>
        )}
      </section>

      {isAdmin && (
        <section className="dashboard-lower admin-dashboard-sections">
          <article className="card">
            <div className="section-title"><h2>Solicitações pendentes</h2><Link to="/solicitacoes">Analisar →</Link></div>
            {solicitacoes.filter((request) => request.status === 'PENDENTE').length === 0
              ? <p className="muted">Nenhuma solicitação pendente.</p>
              : <div className="compact-list">{solicitacoes.filter((request) => request.status === 'PENDENTE').slice(0, 5).map((request) => (
                <div className="compact-row" key={request.id}><strong>{request.nomeProduto}</strong><span>{request.nomeFuncionario}</span><span>{request.tipo}</span></div>
              ))}</div>}
          </article>
          <article className="card">
            <div className="section-title"><h2>Atividades recentes</h2><Link to="/atividades">Histórico completo →</Link></div>
            {atividades.length === 0 ? <p className="muted">Nenhuma atividade registrada.</p> : (
              <div className="compact-list">{atividades.slice(0, 5).map((activity) => (
                <div className="compact-row" key={activity.id}><strong>{activity.nomeUsuario}</strong><span>{activity.operacao}</span><span>{activity.registroTipo}</span></div>
              ))}</div>
            )}
          </article>
        </section>
      )}

    </div>
  )
}
