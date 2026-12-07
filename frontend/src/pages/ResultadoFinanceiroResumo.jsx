import { useEffect, useState } from 'react'
import { getResultadoFinanceiro } from '../services/financeiro'

const formatCurrency = (value) => {
  if (value == null || value === '' || !Number.isFinite(Number(value))) return 'Indisponível'
  return new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(Number(value))
}

const formatCount = (value) =>
  value == null || value === '' || !Number.isFinite(Number(value)) ? 'Indisponível' : Number(value).toLocaleString('pt-BR')

const toneForResult = (value) => {
  if (value == null || value === '' || !Number.isFinite(Number(value))) return 'finance-neutral'
  const amount = Number(value)
  if (amount === 0) return 'finance-neutral'
  return amount > 0 ? 'finance-positive' : 'finance-negative'
}

function currentMonth() {
  const today = new Date()
  return `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}`
}

function monthRange(month) {
  const [year, monthNumber] = month.split('-').map(Number)
  const lastDay = new Date(year, monthNumber, 0).getDate()
  const monthText = String(monthNumber).padStart(2, '0')
  return {
    inicio: `${year}-${monthText}-01`,
    fim: `${year}-${monthText}-${String(lastDay).padStart(2, '0')}`,
  }
}

export default function ResultadoFinanceiroResumo() {
  const [periodo, setPeriodo] = useState(currentMonth)
  const [resultado, setResultado] = useState(null)
  const [carregando, setCarregando] = useState(true)
  const [erro, setErro] = useState('')
  const { inicio, fim } = monthRange(periodo)

  useEffect(() => {
    let ativo = true
    setCarregando(true)
    setErro('')
    getResultadoFinanceiro(`/relatorios/financeiro?inicio=${inicio}&fim=${fim}`)
      .then((dados) => {
        if (ativo) setResultado(dados)
      })
      .catch((error) => {
        if (ativo) {
          setResultado(null)
          setErro(error.message || 'Não foi possível carregar o resultado financeiro.')
        }
      })
      .finally(() => {
        if (ativo) setCarregando(false)
      })

    return () => { ativo = false }
  }, [inicio, fim])

  const suportaPerdas = resultado?.supportsLossAccounting === true
  const indicadores = resultado ? [
    { titulo: 'Faturamento', valor: resultado.faturamento, tom: toneForResult(resultado.faturamento) },
    { titulo: 'Custo das mercadorias vendidas', valor: resultado.custoMercadoriasVendidas, tom: 'finance-neutral' },
    { titulo: 'Lucro bruto', valor: resultado.lucroBruto, tom: toneForResult(resultado.lucroBruto) },
    { titulo: 'Prejuízo nas vendas', valor: resultado.prejuizo, tom: Number(resultado.prejuizo) > 0 ? 'finance-negative' : 'finance-neutral' },
    { titulo: 'Perdas de mercadorias', valor: suportaPerdas ? resultado.perdasMercadorias : null, tom: Number(resultado.perdasMercadorias) > 0 ? 'finance-negative' : 'finance-neutral' },
    { titulo: 'Resultado do período', valor: suportaPerdas ? resultado.resultadoFinanceiro : null, tom: suportaPerdas ? toneForResult(resultado.resultadoFinanceiro) : 'finance-neutral' },
  ] : []

  return (
    <section className="card finance-summary" aria-labelledby="finance-summary-title">
      <header className="finance-summary-header">
        <h2 id="finance-summary-title">Resultado financeiro</h2>
        <label className="finance-period">
          Período
          <input type="month" value={periodo} onChange={(event) => setPeriodo(event.target.value)} />
        </label>
      </header>

      {carregando ? (
        <p className="muted">Carregando resultado financeiro...</p>
      ) : erro ? (
        <p role="alert" style={{ color: '#9b2b2b' }}>{erro}</p>
      ) : resultado && (
        <>
          <div className="finance-result-grid">
            {indicadores.map((item) => (
              <div className="finance-result-card" key={item.titulo}>
                <div className="finance-result-title">{item.titulo}</div>
                <div className={`finance-result-value ${item.tom}`}>{formatCurrency(item.valor)}</div>
              </div>
            ))}
          </div>
          {!suportaPerdas && (
            <p className="finance-result-note" role="status">
              O backend conectado ainda não fornece o cálculo de perdas. Resultado final indisponível até atualizar a API.
            </p>
          )}
          <p className="finance-result-note">
            {formatCount(resultado.quantidadeVendida)} unidades vendidas. {formatCount(resultado.quantidadeSaidasNaoVendas)} unidades em ajustes e outras saídas sem efeito financeiro.
            {resultado.quantidadeVendasSemValoresHistoricos > 0 && ` ${resultado.quantidadeVendasSemValoresHistoricos} unidades sem valores históricos foram excluídas do cálculo.`}
            {resultado.quantidadePerdasSemCustoHistorico > 0 && ` ${resultado.quantidadePerdasSemCustoHistorico} unidades perdidas sem custo histórico foram excluídas do cálculo.`}
            {resultado.produtosComDadosFinanceirosIncompletos > 0 && ` ${resultado.produtosComDadosFinanceirosIncompletos} produtos têm cadastro financeiro incompleto.`}
          </p>
        </>
      )}
    </section>
  )
}