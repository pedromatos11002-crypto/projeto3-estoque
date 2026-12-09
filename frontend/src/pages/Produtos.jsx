import { useEffect, useState } from 'react'
import { useSearchParams, Link } from 'react-router-dom'
import { get, del, post } from '../services/api'

export default function Produtos({ user }) {
  const [produtos, setProdutos] = useState([])
  const [categorias, setCategorias] = useState([])
  const [autorizacoes, setAutorizacoes] = useState([])
  const [solicitacao, setSolicitacao] = useState(null)
  const [justificativa, setJustificativa] = useState('')
  const [enviandoSolicitacao, setEnviandoSolicitacao] = useState(false)
  const [searchParams] = useSearchParams()

  const busca = (searchParams.get('busca') || '').toLowerCase().trim()
  const isAdmin = user?.perfil === 'ADMIN'

  const canCreate = isAdmin ||
    user?.permissoes?.includes('PRODUTO_CADASTRAR')

  const canRequest = !isAdmin &&
    user?.permissoes?.includes('SOLICITAR_ALTERACAO_PRODUTO')

  useEffect(() => {
    carregarProdutos()
    carregarCategorias()

    if (canRequest) {
      carregarAutorizacoes()

      const intervalo = setInterval(carregarAutorizacoes, 5000)

      return () => clearInterval(intervalo)
    } else {
      setAutorizacoes([])
    }
  }, [canRequest, user?.id])

  function carregarProdutos() {
    get('/produtos')
      .then(dados => {
        setProdutos(Array.isArray(dados) ? dados : [])
      })
      .catch(erro => {
        console.error('Erro ao carregar produtos:', erro)
        setProdutos([])
      })
  }

  function carregarCategorias() {
    get('/categorias')
      .then(dados => {
        setCategorias(Array.isArray(dados) ? dados : [])
      })
      .catch(erro => {
        console.error('Erro ao carregar categorias:', erro)
        setCategorias([])
      })
  }

  function carregarAutorizacoes() {
    return get('/solicitacoes-produto')
      .then(dados => {
        setAutorizacoes(Array.isArray(dados) ? dados : [])
      })
      .catch(erro => {
        console.error('Erro ao carregar autorizações:', erro)
        setAutorizacoes([])
      })
  }

  function possuiAutorizacao(produtoId) {
    return autorizacoes.some(item =>
      String(item.produtoId) === String(produtoId) &&
      item.tipo === 'AUTORIZACAO_EDICAO' &&
      item.status === 'APROVADA'
    )
  }

  function possuiSolicitacaoPendente(produtoId) {
    return autorizacoes.some(item =>
      String(item.produtoId) === String(produtoId) &&
      item.tipo === 'AUTORIZACAO_EDICAO' &&
      item.status === 'PENDENTE'
    )
  }

  function nomeCategoria(categoriaId) {
    const categoria = categorias.find(
      item => String(item.id) === String(categoriaId)
    )

    return categoria ? categoria.nome : '(sem categoria)'
  }

  function excluir(id) {
    const confirmar = window.confirm(
      'Deseja realmente excluir este produto?'
    )

    if (!confirmar) return

    del(`/produtos/${id}`)
      .then(() => {
        carregarProdutos()
      })
      .catch(erro => {
        console.error('Erro ao excluir produto:', erro)
        window.alert('Não foi possível excluir o produto.')
      })
  }

  function formatarPreco(valor) {
    return Number(valor || 0).toLocaleString('pt-BR', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    })
  }

  function abrirSolicitacao(produto, tipo) {
    setJustificativa('')
    setSolicitacao({ produto, tipo })
  }

  async function enviarSolicitacao(event) {
    event.preventDefault()

    if (!justificativa.trim()) {
      window.alert('Informe uma justificativa.')
      return
    }

    setEnviandoSolicitacao(true)

    try {
      await post('/solicitacoes-produto', {
        produtoId: solicitacao.produto.id,
        tipo: solicitacao.tipo,
        justificativa: justificativa.trim()
      })

      setSolicitacao(null)
      await carregarAutorizacoes()

      window.alert(
        'Solicitação enviada para aprovação do administrador.'
      )
    } catch (erro) {
      window.alert(
        erro.message || 'Não foi possível enviar a solicitação.'
      )
    } finally {
      setEnviandoSolicitacao(false)
    }
  }

  const produtosFiltrados = produtos.filter(produto => {
    if (!busca) return true

    const nome = String(produto.nome || '').toLowerCase()

    const descricao = String(
      produto.descricao || ''
    ).toLowerCase()

    const categoria = String(
      nomeCategoria(produto.categoriaId)
    ).toLowerCase()

    return (
      nome.includes(busca) ||
      descricao.includes(busca) ||
      categoria.includes(busca)
    )
  })

  return (
    <div>
      <div className="space-between mb-12">
        <h1>Produtos</h1>

        {canCreate && (
          <Link
            to="/produtos/novo"
            className="btn btn-primary"
            style={{ textDecoration: 'none' }}
          >
            Novo produto
          </Link>
        )}
      </div>

      {busca && (
        <div
          style={{
            marginBottom: '15px',
            padding: '12px',
            borderRadius: '8px'
          }}
        >
          Resultados para: <strong>{busca}</strong>

          <span style={{ marginLeft: '10px' }}>
            ({produtosFiltrados.length} produto
            {produtosFiltrados.length !== 1 ? 's' : ''})
          </span>
        </div>
      )}

      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Nome</th>
              <th>Categoria</th>

              {isAdmin && <th>Custo de compra</th>}

              <th>Preço de venda</th>
              <th>Validade</th>

              {isAdmin && <th>Lucro bruto unitário</th>}
              {isAdmin && <th>Preço anterior</th>}

              <th>Estoque</th>

              {isAdmin && <th>Dados financeiros</th>}

              {(canCreate || canRequest) && <th>Ações</th>}
            </tr>
          </thead>

          <tbody>
            {produtosFiltrados.length === 0 ? (
              <tr>
                <td
                  colSpan={
                    5 +
                    (isAdmin ? 4 : 0) +
                    (canCreate || canRequest ? 1 : 0)
                  }
                  style={{
                    textAlign: 'center',
                    padding: '30px'
                  }}
                >
                  {busca
                    ? `Nenhum produto encontrado para "${busca}".`
                    : 'Nenhum produto cadastrado.'}
                </td>
              </tr>
            ) : (
              produtosFiltrados.map(produto => {
                const estoqueBaixo =
                  Number(produto.quantidadeEstoque || 0) <=
                  Number(produto.estoqueMinimo || 0)

                const dadosFinanceirosCompletos =
                  produto.custoCompraUnitario != null &&
                  Number(produto.custoCompraUnitario) >= 0 &&
                  produto.precoVendaUnitario != null &&
                  Number(produto.precoVendaUnitario) >= 0

                const lucroUnitario = dadosFinanceirosCompletos
                  ? produto.lucroBrutoUnitario
                  : null

                const autorizado =
                  canRequest && possuiAutorizacao(produto.id)

                const pendente =
                  canRequest && possuiSolicitacaoPendente(produto.id)

                return (
                  <tr
                    key={produto.id}
                    className={estoqueBaixo ? 'low-stock' : ''}
                  >
                    <td>{produto.nome}</td>

                    <td>
                      {nomeCategoria(produto.categoriaId)}
                    </td>

                    {isAdmin && (
                      <td>
                        {produto.custoCompraUnitario == null
                          ? 'Incompleto'
                          : `R$ ${formatarPreco(produto.custoCompraUnitario)}`}
                      </td>
                    )}

                    <td>
                      {produto.precoVendaUnitario == null
                        ? 'Incompleto'
                        : `R$ ${formatarPreco(produto.precoVendaUnitario)}`}
                    </td>

                    <td>
                      {produto.dataValidade
                        ? new Date(
                            `${produto.dataValidade}T00:00:00`
                          ).toLocaleDateString('pt-BR')
                        : '—'}
                    </td>

                    {isAdmin && (
                      <td>
                        {lucroUnitario == null
                          ? '—'
                          : `R$ ${formatarPreco(lucroUnitario)}`}
                      </td>
                    )}

                    {isAdmin && (
                      <td>
                        {produto.precoUnitario == null
                          ? '—'
                          : `R$ ${formatarPreco(produto.precoUnitario)}`}
                      </td>
                    )}

                    <td>{produto.quantidadeEstoque}</td>

                    {isAdmin && (
                      <td
                        style={{
                          color: dadosFinanceirosCompletos
                            ? '#397653'
                            : '#9a6b27'
                        }}
                      >
                        {dadosFinanceirosCompletos
                          ? 'Completo'
                          : 'Incompleto'}
                      </td>
                    )}

                    {(canCreate || canRequest) && (
                      <td>
                        {(isAdmin || autorizado) && (
                          <Link
                            to={`/produtos/${produto.id}/editar`}
                            className="btn btn-secondary"
                            style={{
                              textDecoration: 'none',
                              marginRight: '8px'
                            }}
                          >
                            Editar
                          </Link>
                        )}

                        {isAdmin && (
                          <button
                            className="btn btn-danger"
                            onClick={() => excluir(produto.id)}
                          >
                            Excluir
                          </button>
                        )}

                        {canRequest && (
                          <>
                            {!autorizado && (
                              <button
                                className="btn btn-secondary"
                                type="button"
                                disabled={pendente}
                                style={{ marginRight: '8px' }}
                                onClick={() =>
                                  abrirSolicitacao(
                                    produto,
                                    'AUTORIZACAO_EDICAO'
                                  )
                                }
                              >
                                {pendente
                                  ? 'Aguardando aprovação'
                                  : 'Solicitar autorização'}
                              </button>
                            )}

                            <button
                              className="btn btn-danger"
                              type="button"
                              onClick={() =>
                                abrirSolicitacao(
                                  produto,
                                  'EXCLUSAO'
                                )
                              }
                            >
                              Solicitar exclusão
                            </button>
                          </>
                        )}
                      </td>
                    )}
                  </tr>
                )
              })
            )}
          </tbody>
        </table>
      </div>

      {solicitacao && (
        <div
          className="modal-backdrop"
          role="presentation"
        >
          <form
            className="card password-reset-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="product-request-title"
            onSubmit={enviarSolicitacao}
          >
            <h2 id="product-request-title">
              {solicitacao.tipo === 'AUTORIZACAO_EDICAO'
                ? 'Solicitar autorização de edição'
                : 'Solicitar exclusão'}
            </h2>

            <p className="muted">
              Produto: {solicitacao.produto.nome}
            </p>

            <p className="muted">
              {solicitacao.tipo === 'AUTORIZACAO_EDICAO'
                ? 'Após a aprovação, você poderá editar este produto uma única vez.'
                : 'A exclusão será realizada após a aprovação do administrador.'}
            </p>

            <label htmlFor="request-reason">
              Justificativa
            </label>

            <textarea
              id="request-reason"
              value={justificativa}
              onChange={event =>
                setJustificativa(event.target.value)
              }
              required
              maxLength={1000}
              placeholder="Informe o motivo da solicitação..."
            />

            <div className="space-between">
              <button
                className="btn btn-secondary"
                type="button"
                onClick={() => setSolicitacao(null)}
              >
                Cancelar
              </button>

              <button
                className="btn btn-primary"
                type="submit"
                disabled={enviandoSolicitacao}
              >
                {enviandoSolicitacao
                  ? 'Enviando...'
                  
                  : 'Enviar solicitação'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  )
}