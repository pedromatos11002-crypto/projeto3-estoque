import { useEffect, useMemo, useState } from 'react'
import { jsPDF } from 'jspdf'
import { get, request } from '../services/api'
import { getResultadoFinanceiro } from '../services/financeiro'

const formatCurrency = (value) =>
  new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(Number(value || 0))

const formatOptionalCurrency = (value) => {
  if (value == null || value === '' || !Number.isFinite(Number(value))) return 'Indisponível'
  return formatCurrency(value)
}

const formatCount = (value) =>
  value == null || value === '' || !Number.isFinite(Number(value)) ? 'Indisponível' : Number(value).toLocaleString('pt-BR')

const toneForResult = (value) => {
  if (value == null || value === '' || !Number.isFinite(Number(value))) return 'finance-neutral'
  const amount = Number(value)
  if (amount === 0) return 'finance-neutral'
  return amount > 0 ? 'finance-positive' : 'finance-negative'
}

const formatPeriodLabel = (dateValue) => {
  if (!dateValue) return 'Sem data'
  const date = new Date(dateValue)
  if (Number.isNaN(date.getTime())) return 'Sem data'
  return date.toLocaleDateString('pt-BR', { month: 'short', year: '2-digit' })
}

export default function Graficos() {
  const [produtos, setProdutos] = useState([])
  const [movimentacoes, setMovimentacoes] = useState([])
  const [relatoriosSalvos, setRelatoriosSalvos] = useState([])
  const [carregando, setCarregando] = useState(true)
  const [salvandoRelatorio, setSalvandoRelatorio] = useState(false)
  const [mensagemRelatorio, setMensagemRelatorio] = useState('')
  const [erroRelatorio, setErroRelatorio] = useState('')
  const [gerandoPdf, setGerandoPdf] = useState(false)
  const [resultadoFinanceiro, setResultadoFinanceiro] = useState(null)
  const [carregandoFinanceiro, setCarregandoFinanceiro] = useState(true)
  const [erroFinanceiro, setErroFinanceiro] = useState('')
  const [periodoSelecionado, setPeriodoSelecionado] = useState(() => {
    const hoje = new Date()
    return `${hoje.getFullYear()}-${String(hoje.getMonth() + 1).padStart(2, '0')}`
  })

  const carregarRelatoriosSalvos = async () => {
    try {
      const dados = await get('/relatorios')
      setRelatoriosSalvos(Array.isArray(dados) ? dados : [])
    } catch (err) {
      console.error('Erro carregando relatórios salvos:', err)
      setRelatoriosSalvos([])
    }
  }

  useEffect(() => {
    Promise.all([
      get('/produtos'),
      get('/movimentacoes'),
    ])
      .then(([produtosData, movimentacoesData]) => {
        setProdutos(Array.isArray(produtosData) ? produtosData : [])
        setMovimentacoes(Array.isArray(movimentacoesData) ? movimentacoesData : [])
      })
      .catch((err) => {
        console.error('Erro carregando dados para gráficos', err)
        setProdutos([])
        setMovimentacoes([])
      })
      .finally(() => {
        setCarregando(false)
      })

    carregarRelatoriosSalvos()
  }, [])

  const [anoFinanceiro, mesFinanceiro] = periodoSelecionado.split('-').map(Number)
  const inicioFinanceiro = `${anoFinanceiro}-${String(mesFinanceiro).padStart(2, '0')}-01`
  const ultimoDiaFinanceiro = new Date(anoFinanceiro, mesFinanceiro, 0).getDate()
  const fimFinanceiro = `${anoFinanceiro}-${String(mesFinanceiro).padStart(2, '0')}-${String(ultimoDiaFinanceiro).padStart(2, '0')}`

  useEffect(() => {
    let ativo = true
    setCarregandoFinanceiro(true)
    setErroFinanceiro('')
    getResultadoFinanceiro(`/relatorios/financeiro?inicio=${inicioFinanceiro}&fim=${fimFinanceiro}`)
      .then((dados) => {
        if (ativo) setResultadoFinanceiro(dados)
      })
      .catch((erro) => {
        console.error('Erro carregando resultado financeiro:', erro)
        if (ativo) {
          setResultadoFinanceiro(null)
          setErroFinanceiro(erro.message || 'Não foi possível carregar o resultado financeiro.')
        }
      })
      .finally(() => {
        if (ativo) setCarregandoFinanceiro(false)
      })

    return () => { ativo = false }
  }, [inicioFinanceiro, fimFinanceiro])

  const entradasTotais = useMemo(
    () => movimentacoes
      .filter((m) => String(m.tipo || '').toUpperCase() === 'ENTRADA')
      .reduce((sum, m) => sum + (Number(m.quantidade) || 0), 0),
    [movimentacoes]
  )

  const saidasTotais = useMemo(
    () => movimentacoes
      .filter((m) => String(m.tipo || '').toUpperCase() === 'SAIDA')
      .reduce((sum, m) => sum + (Number(m.quantidade) || 0), 0),
    [movimentacoes]
  )

  const totalEstoque = useMemo(
    () => produtos.reduce((sum, produto) => sum + ((Number(produto.precoUnitario) || 0) * (Number(produto.quantidadeEstoque) || 0)), 0),
    [produtos]
  )

  const periodos = useMemo(() => {
    const dadosPorPeriodo = new Map()

    movimentacoes.forEach((m) => {
      if (!m.data) return
      const data = new Date(m.data)
      if (Number.isNaN(data.getTime())) return

      const key = `${data.getFullYear()}-${String(data.getMonth() + 1).padStart(2, '0')}`
      const existente = dadosPorPeriodo.get(key) || {
        key,
        label: formatPeriodLabel(`${data.getFullYear()}-${String(data.getMonth() + 1).padStart(2, '0')}-01T00:00:00`),
        entrada: 0,
        saida: 0,
      }

      const tipo = String(m.tipo || '').toUpperCase()
      if (tipo === 'ENTRADA') existente.entrada += Number(m.quantidade) || 0
      if (tipo === 'SAIDA') existente.saida += Number(m.quantidade) || 0

      dadosPorPeriodo.set(key, existente)
    })

    return Array.from(dadosPorPeriodo.values()).sort((a, b) => a.key.localeCompare(b.key)).slice(-6)
  }, [movimentacoes])

  const intervaloGrafico = Math.max(1, Math.ceil(Math.max(0, ...periodos.flatMap((item) => [item.entrada, item.saida])) / 4))
  const maiorValorPeriodo = intervaloGrafico * 4
  const escalaGrafico = Array.from({ length: 5 }, (_, index) => maiorValorPeriodo - index * intervaloGrafico)
  const supportsLossAccounting = resultadoFinanceiro?.supportsLossAccounting === true
  const supportsSalesDetails = resultadoFinanceiro?.supportsSalesDetails === true
  const produtosVendidos = Array.isArray(resultadoFinanceiro?.produtosVendidos)
    ? resultadoFinanceiro.produtosVendidos
    : []
  const produtosPerdidos = Array.isArray(resultadoFinanceiro?.produtosPerdidos)
    ? resultadoFinanceiro.produtosPerdidos
    : []

  const baixarBlob = (blob, nomeArquivo) => {
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = nomeArquivo
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
  }

  const salvarRelatorioNoBackend = async (blob, nomeArquivo) => {
    const formData = new FormData()
    formData.append('arquivo', blob, nomeArquivo)
    formData.append('nome', nomeArquivo)

    const resposta = await request('/relatorios', {
      method: 'POST',
      body: formData,
    })

    const texto = await resposta.text()
    if (!resposta.ok) {
      if (resposta.status === 413) {
        throw new Error('O PDF excede o limite de 10 MB. Gere um arquivo menor e tente novamente.')
      }
      if (resposta.status === 400) {
        let detalhe = null
        try { detalhe = JSON.parse(texto)?.message } catch {}
        throw new Error(detalhe || 'O arquivo enviado não é um PDF válido.')
      }
      if (resposta.status === 401) throw new Error('Sua sessão expirou. Entre novamente para salvar o relatório.')
      if (resposta.status === 403) throw new Error('Seu perfil não tem autorização para salvar relatórios.')
      throw new Error('Não foi possível salvar o relatório agora. Tente novamente.')
      throw new Error(texto || 'Erro ao salvar relatório.')
    }

    try {
      return texto ? JSON.parse(texto) : null
    } catch {
      return null
    }
  }

  const baixarRelatorioSalvo = async (id, nome) => {
    const resposta = await request(`/relatorios/${id}/download`)

    if (!resposta.ok) {
      throw new Error('Não foi possível baixar o relatório salvo.')
    }

    const blob = await resposta.blob()
    const nomeArquivo = nome.toLowerCase().endsWith('.pdf') ? nome : `${nome}.pdf`
    baixarBlob(blob, nomeArquivo)
  }

  const excluirRelatorioSalvo = async (id) => {
    const resposta = await request(`/relatorios/${id}`, {
      method: 'DELETE',
    })

    if (!resposta.ok) {
      throw new Error('Não foi possível excluir o relatório salvo.')
    }

    await carregarRelatoriosSalvos()
  }

  const gerarPdf = async () => {
    setGerandoPdf(true)
    setSalvandoRelatorio(true)
    setMensagemRelatorio('')
    setErroRelatorio('')

    try {
      const doc = new jsPDF({ unit: 'pt', format: 'a4' })
      const dataGeracao = new Date().toLocaleDateString('pt-BR')
      const dia = String(new Date().getDate()).padStart(2, '0')
      const nomeArquivo = `relatorio-${dia}.pdf`

      const linhas = [
        'SISTEMA INTEGRADO DE GESTÃO DA QUALIDADE',
        'Relatório: Gráficos',
        `Data de geração: ${dataGeracao}`,
        '',
        `Entradas: ${entradasTotais}`,
        `Saídas: ${saidasTotais}`,
        `Valor total do estoque: ${formatCurrency(totalEstoque)}`,
        `Período financeiro: ${inicioFinanceiro} a ${fimFinanceiro}`,
        `Faturamento: ${formatOptionalCurrency(resultadoFinanceiro?.faturamento)}`,
        `Custo das mercadorias vendidas: ${formatOptionalCurrency(resultadoFinanceiro?.custoMercadoriasVendidas)}`,
        `Lucro bruto das vendas: ${formatOptionalCurrency(resultadoFinanceiro?.lucroBruto)}`,
        `Prejuízo nas vendas: ${formatOptionalCurrency(resultadoFinanceiro?.prejuizo)}`,
        `Perdas de mercadorias: ${supportsLossAccounting ? formatOptionalCurrency(resultadoFinanceiro?.perdasMercadorias) : 'Indisponível: backend antigo'}`,
        `Quantidade perdida: ${supportsLossAccounting ? formatCount(resultadoFinanceiro?.quantidadePerdida) : 'Indisponível: backend antigo'} unidades`,
        `Resultado financeiro final: ${supportsLossAccounting ? formatOptionalCurrency(resultadoFinanceiro?.resultadoFinanceiro) : 'Indisponível: backend antigo sem cálculo de perdas'}`,
        '',
        'Períodos:',
      ]

      periodos.forEach((periodo) => {
        linhas.push(`- ${periodo.label}: entradas ${periodo.entrada}, saídas ${periodo.saida}`)
      })

      if (periodos.length === 0) {
        linhas.push('- Sem dados de movimentação para exibir por período.')
      }

      linhas.push('', 'Produtos vendidos no período:')
      if (!supportsSalesDetails) {
        linhas.push('Detalhamento de produtos vendidos indisponível: atualize o backend.')
      } else if (produtosVendidos.length) {
        produtosVendidos.forEach((produto) => {
          linhas.push(`${produto.nomeProduto} | ${formatCount(produto.quantidadeVendida)} un. | Faturamento ${formatOptionalCurrency(produto.faturamento)} | CMV ${formatOptionalCurrency(produto.cmv)} | Lucro bruto ${formatOptionalCurrency(produto.lucroBruto)}`)
        })
      } else {
        linhas.push('Nenhuma venda com dados financeiros completos no período.')
      }
      linhas.push('', 'Produtos perdidos no período:')
      if (!supportsLossAccounting) {
        linhas.push('Detalhamento de perdas indisponível: atualize o backend.')
      } else if (produtosPerdidos.length) {
        produtosPerdidos.forEach((produto) => {
          linhas.push(`${produto.nomeProduto} | ${formatCount(produto.quantidadePerdida)} un. | Custo unitário histórico ${formatOptionalCurrency(produto.custoUnitarioHistorico)} | Valor perdido ${formatOptionalCurrency(produto.valorTotalPerdido)}`)
        })
      } else {
        linhas.push('Nenhuma perda com custo histórico completo no período.')
      }
      linhas.push(`Ajustes e outras saídas sem efeito financeiro: ${formatCount(resultadoFinanceiro?.quantidadeSaidasNaoVendas)} unidades.`)
      if (resultadoFinanceiro?.quantidadeVendasSemValoresHistoricos) {
        linhas.push(`Vendas sem valores históricos: ${resultadoFinanceiro.quantidadeVendasSemValoresHistoricos} unidades; excluídas do cálculo financeiro.`)
      }
      if (resultadoFinanceiro?.quantidadePerdasSemCustoHistorico) {
        linhas.push(`Perdas sem custo histórico: ${resultadoFinanceiro.quantidadePerdasSemCustoHistorico} unidades; excluídas do cálculo financeiro.`)
      }
      if (!supportsLossAccounting) {
        linhas.push('Resultado final não calculado porque esta versão da API não informa perdas de estoque.')
      }
      if (resultadoFinanceiro?.produtosComDadosFinanceirosIncompletos) {
        linhas.push(`Produtos com cadastro financeiro incompleto: ${resultadoFinanceiro.produtosComDadosFinanceirosIncompletos}.`)
      }

      let cursorY = 60
      doc.setFont('helvetica', 'bold')
      doc.setFontSize(16)
      doc.text(linhas[0], 40, cursorY)

      cursorY += 28
      doc.setFont('helvetica', 'normal')
      doc.setFontSize(11)

      linhas.slice(1).forEach((linha) => {
        if (cursorY > 760) {
          doc.addPage()
          cursorY = 60
        }

        const partes = doc.splitTextToSize(linha, 515)
        doc.text(partes, 40, cursorY)
        cursorY += partes.length * 15
      })

      const pdfBlob = doc.output('blob')
      baixarBlob(pdfBlob, nomeArquivo)
      await salvarRelatorioNoBackend(pdfBlob, nomeArquivo)
      await carregarRelatoriosSalvos()
      setMensagemRelatorio('PDF gerado e salvo com sucesso.')
    } catch (error) {
      if (error instanceof TypeError) {
        setErroRelatorio('NÃ£o foi possÃ­vel conectar ao serviÃ§o de relatÃ³rios. Verifique sua conexÃ£o e tente novamente.')
        return
      }
      if (error?.message) {
        setErroRelatorio(error.message)
        return
      }
      console.error('Erro ao gerar PDF do relatório:', error)
      setErroRelatorio('Não foi possível gerar ou salvar o PDF do relatório.')
    } finally {
      setGerandoPdf(false)
      setSalvandoRelatorio(false)
    }
  }

  return (
    <div className="graficos-page">
      <style>{`
        .graficos-page h1 { margin: 0 0 20px; }
        .graficos-header { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 20px; }
        .graficos-header h1 { margin: 0; }
        .graficos-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 24px; margin-bottom: 24px; }
        .saved-reports { display: grid; gap: 12px; }
        .saved-report { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 14px 16px; border: 1px solid #edf3ef; border-radius: 12px; background: #f8faf9; }
        .saved-report-meta { display: flex; flex-direction: column; gap: 4px; }
        .saved-report-name { font-weight: 700; }
        .saved-report-date { color: var(--muted); font-size: 12px; }
        .saved-report-actions { display: flex; gap: 8px; }
        .saved-report-actions .btn { min-width: 110px; }
        .relatorio-status { margin-top: 12px; font-size: 13px; }
        .relatorio-status.success { color: #1f7a4d; }
        .relatorio-status.error { color: #b23a3a; }
        .graficos-card { background: var(--card); border-radius: 14px; box-shadow: var(--shadow); padding: 22px; }
        .graficos-card .label { font-size: 13px; color: var(--muted); font-weight: 700; margin-bottom: 8px; }
        .graficos-card .valor { font-size: 28px; font-weight: 800; color: var(--text); }
        .graficos-card .sub { margin-top: 8px; color: var(--muted); font-size: 13px; }
        .graficos-panel { background: var(--card); border-radius: 14px; box-shadow: var(--shadow); padding: 22px; margin-bottom: 24px; }
        .graficos-panel h2 { margin: 0 0 18px; font-size: 1.2rem; }
        .chart-legend { display: flex; flex-wrap: wrap; gap: 18px; margin: -4px 0 16px; color: var(--muted); font-size: 13px; }
        .chart-legend span { display: inline-flex; align-items: center; gap: 8px; }
        .chart-legend i { width: 10px; height: 10px; border-radius: 3px; }
        .legend-entry { background: var(--primary); }
        .legend-exit { background: var(--danger); }
        .chart-plot { display: grid; grid-template-columns: 42px minmax(0, 1fr); gap: 8px; min-height: 220px; padding-top: 8px; }
        .chart-y-axis { display: flex; flex-direction: column; justify-content: space-between; padding: 0 0 30px; color: var(--muted); font-size: 11px; text-align: right; }
        .chart-bars-area { display: flex; align-items: stretch; gap: 12px; min-width: 0; overflow-x: auto; border-bottom: 1px solid var(--primary-100); background: repeating-linear-gradient(to bottom, transparent 0 calc(25% - 1px), var(--primary-100) calc(25% - 1px) 25%); }
        .chart-col { flex: 1; min-width: 62px; display: grid; grid-template-rows: minmax(0, 1fr) 24px; gap: 6px; }
        .bars { display: flex; align-items: end; justify-content: center; gap: 6px; width: 100%; }
        .bar { width: min(26px, 38%); min-height: 0; border-radius: 6px 6px 0 0; transition: height 180ms ease; }
        .bar-entrada { background: var(--primary); }
        .bar-saida { background: var(--danger); }
        .chart-label { color: var(--muted); font-size: 12px; text-align: center; }
        .result-info { margin-top: 18px; color: var(--muted); font-size: 14px; line-height: 1.5; }
        @media (max-width: 720px) {
          .chart-plot { grid-template-columns: 34px minmax(0, 1fr); gap: 6px; }
          .chart-bars-area { gap: 8px; }
          .chart-col { min-width: 56px; }
          .graficos-header { align-items: flex-start; flex-wrap: wrap; }
        }
      `}</style>

      <div className="graficos-header">
        <h1>Gráficos</h1>
        {!carregando && (
          <button
            type="button"
            className="btn btn-primary"
            disabled={gerandoPdf || salvandoRelatorio || carregandoFinanceiro || !resultadoFinanceiro}
            onClick={gerarPdf}
          >
            {gerandoPdf || salvandoRelatorio ? 'Gerando PDF...' : 'Gerar PDF'}
          </button>
        )}
      </div>

      {mensagemRelatorio && (
        <div className="relatorio-status success">{mensagemRelatorio}</div>
      )}
      {erroRelatorio && (
        <div className="relatorio-status error">{erroRelatorio}</div>
      )}

      {carregando ? (
        <div className="graficos-panel">Carregando dados...</div>
      ) : (
        <>
          <div className="graficos-grid">
            <div className="graficos-card">
              <div className="label">Entradas</div>
              <div className="valor">{entradasTotais}</div>
              <div className="sub">Quantidade total registrada como entrada</div>
            </div>

            <div className="graficos-card">
              <div className="label">Saídas</div>
              <div className="valor">{saidasTotais}</div>
              <div className="sub">Quantidade total registrada como saída</div>
            </div>

            <div className="graficos-card">
              <div className="label">Valor total do estoque</div>
              <div className="valor">{formatCurrency(totalEstoque)}</div>
              <div className="sub">Baseado em preço unitário × quantidade em estoque</div>
            </div>
          </div>

          <div className="graficos-panel">
            <h2>Entradas x saídas</h2>

            {periodos.length > 0 ? (
              <>
                <div className="chart-legend" aria-label="Legenda do gráfico">
                  <span><i className="legend-entry" aria-hidden="true" />Entradas</span>
                  <span><i className="legend-exit" aria-hidden="true" />Saídas</span>
                </div>
                <div className="chart-plot">
                  <div className="chart-y-axis" aria-label="Escala de quantidades">
                    {escalaGrafico.map((valor) => <span key={valor}>{valor}</span>)}
                  </div>
                  <div className="chart-bars-area">
                    {periodos.map((periodo) => (
                      <div className="chart-col" key={periodo.key}>
                        <div className="bars">
                          <div className="bar bar-entrada" style={{ height: `${(periodo.entrada / maiorValorPeriodo) * 100}%` }} title={`Entradas: ${periodo.entrada}`} />
                          <div className="bar bar-saida" style={{ height: `${(periodo.saida / maiorValorPeriodo) * 100}%` }} title={`Saídas: ${periodo.saida}`} />
                        </div>
                        <div className="chart-label">{periodo.label}</div>
                      </div>
                    ))}
                  </div>
                </div>
              </>
            ) : (
              <div className="sub">Sem dados de movimentação com data suficiente para agrupar por período.</div>
            )}
          </div>

          <div className="graficos-panel">
            <div className="graficos-header">
              <h2>Resultado financeiro</h2>
              <label className="finance-period">
                <span>Período</span>
                <input type="month" value={periodoSelecionado} onChange={(e) => setPeriodoSelecionado(e.target.value)} />
              </label>
            </div>
            {carregandoFinanceiro ? (
              <div className="result-info">Carregando resultado financeiro...</div>
            ) : erroFinanceiro ? (
              <div className="result-info" role="alert">{erroFinanceiro}</div>
            ) : resultadoFinanceiro && (
              <>
                <div className="finance-result-grid">
                  <div className="finance-result-card">
                    <div className="finance-result-title">Faturamento</div>
                    <div className={`finance-result-value ${toneForResult(resultadoFinanceiro.faturamento)}`}>{formatOptionalCurrency(resultadoFinanceiro.faturamento)}</div>
                  </div>
                  <div className="finance-result-card">
                    <div className="finance-result-title">Custo das mercadorias vendidas</div>
                    <div className="finance-result-value finance-neutral">{formatOptionalCurrency(resultadoFinanceiro.custoMercadoriasVendidas)}</div>
                  </div>
                  <div className="finance-result-card">
                    <div className="finance-result-title">Lucro bruto</div>
                    <div className={`finance-result-value ${toneForResult(resultadoFinanceiro.lucroBruto)}`}>{formatOptionalCurrency(resultadoFinanceiro.lucroBruto)}</div>
                  </div>
                  <div className="finance-result-card">
                    <div className="finance-result-title">Prejuízo nas vendas</div>
                    <div className={`finance-result-value ${Number(resultadoFinanceiro.prejuizo) > 0 ? 'finance-negative' : 'finance-neutral'}`}>{formatOptionalCurrency(resultadoFinanceiro.prejuizo)}</div>
                  </div>
                  <div className="finance-result-card">
                    <div className="finance-result-title">Perdas de mercadorias</div>
                    <div className={`finance-result-value ${Number(resultadoFinanceiro.perdasMercadorias) > 0 ? 'finance-negative' : 'finance-neutral'}`}>{supportsLossAccounting ? formatOptionalCurrency(resultadoFinanceiro.perdasMercadorias) : 'Indisponível'}</div>
                  </div>
                  <div className="finance-result-card">
                    <div className="finance-result-title">Resultado do período</div>
                    <div className={`finance-result-value ${supportsLossAccounting ? toneForResult(resultadoFinanceiro.resultadoFinanceiro) : 'finance-neutral'}`}>{supportsLossAccounting ? formatOptionalCurrency(resultadoFinanceiro.resultadoFinanceiro) : 'Indisponível'}</div>
                  </div>
                </div>
                <div className="result-info">
                  {!supportsLossAccounting && <div role="status">A API conectada ainda não fornece o cálculo de perdas. Atualize o backend para exibir o resultado final do período.</div>}
                  {formatCount(resultadoFinanceiro.quantidadeSaidasNaoVendas)} unidades em ajustes e outras saídas sem efeito financeiro.
                  {resultadoFinanceiro.quantidadeVendasSemValoresHistoricos > 0 && ` ${resultadoFinanceiro.quantidadeVendasSemValoresHistoricos} unidades vendidas sem valores históricos foram excluídas do cálculo.`}
                  {resultadoFinanceiro.quantidadePerdasSemCustoHistorico > 0 && ` ${resultadoFinanceiro.quantidadePerdasSemCustoHistorico} unidades perdidas sem custo histórico foram excluídas do cálculo.`}
                  {resultadoFinanceiro.produtosComDadosFinanceirosIncompletos > 0 && ` ${resultadoFinanceiro.produtosComDadosFinanceirosIncompletos} produtos têm dados financeiros incompletos.`}
                </div>
                <div className="table-wrap" style={{ marginTop: 18 }}>
                  <table>
                    <thead>
                      <tr><th>Produto vendido</th><th>Quantidade</th><th>Faturamento</th><th>CMV</th><th>Lucro bruto</th></tr>
                    </thead>
                    <tbody>
                      {!supportsSalesDetails ? (
                        <tr><td colSpan="5" style={{ textAlign: 'center' }}>Detalhamento indisponível na versão antiga do backend.</td></tr>
                      ) : produtosVendidos.length === 0 ? (
                        <tr><td colSpan="5" style={{ textAlign: 'center' }}>Nenhuma venda com valores históricos completos no período.</td></tr>
                      ) : produtosVendidos.map((produto, index) => (
                        <tr key={produto.produtoId ?? `${produto.nomeProduto}-${index}`}>
                          <td>{produto.nomeProduto}</td>
                          <td>{formatCount(produto.quantidadeVendida)}</td>
                          <td>{formatOptionalCurrency(produto.faturamento)}</td>
                          <td>{formatOptionalCurrency(produto.cmv)}</td>
                          <td>{formatOptionalCurrency(produto.lucroBruto)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <div className="table-wrap" style={{ marginTop: 18 }}>
                  <table>
                    <thead>
                      <tr><th>Produto perdido</th><th>Quantidade perdida</th><th>Custo unitário histórico</th><th>Valor total perdido</th></tr>
                    </thead>
                    <tbody>
                      {!supportsLossAccounting ? (
                        <tr><td colSpan="4" style={{ textAlign: 'center' }}>Detalhamento de perdas indisponível na versão antiga do backend.</td></tr>
                      ) : produtosPerdidos.length === 0 ? (
                        <tr><td colSpan="4" style={{ textAlign: 'center' }}>Nenhuma perda com custo histórico completo no período.</td></tr>
                      ) : produtosPerdidos.map((produto, index) => (
                        <tr key={produto.movimentacaoId ?? `${produto.produtoId}-${index}`}>
                          <td>{produto.nomeProduto}</td>
                          <td>{formatCount(produto.quantidadePerdida)}</td>
                          <td>{formatOptionalCurrency(produto.custoUnitarioHistorico)}</td>
                          <td>{formatOptionalCurrency(produto.valorTotalPerdido)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </>
            )}
          </div>

          <div className="graficos-panel">
            <h2>Relatórios salvos</h2>
            {relatoriosSalvos.length === 0 ? (
              <div className="sub">Nenhum relatório salvo no sistema.</div>
            ) : (
              <div className="saved-reports">
                {relatoriosSalvos.map((relatorio) => (
                  <div className="saved-report" key={relatorio.id}>
                    <div className="saved-report-meta">
                      <div className="saved-report-name">{relatorio.nome}</div>
                      <div className="saved-report-date">Gerado em {relatorio.dataGeracao}</div>
                    </div>

                    <div className="saved-report-actions">
                      <button
                        type="button"
                        className="btn btn-secondary"
                        onClick={() => baixarRelatorioSalvo(relatorio.id, relatorio.nome)}
                      >
                        Baixar PDF
                      </button>

                      <button
                        type="button"
                        className="btn btn-danger"
                        onClick={() => excluirRelatorioSalvo(relatorio.id)}
                      >
                        Excluir
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </>
      )}
    </div>
  )
}
