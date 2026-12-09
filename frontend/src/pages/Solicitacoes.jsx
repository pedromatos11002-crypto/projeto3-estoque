import { useEffect, useState } from 'react'
import { get, patch } from '../services/api'

export default function Solicitacoes({ user }) {
  const isAdmin = user?.perfil === 'ADMIN'

  const [solicitacoes, setSolicitacoes] = useState([])
  const [respostas, setRespostas] = useState({})
  const [carregando, setCarregando] = useState(true)
  const [processando, setProcessando] = useState(null)
  const [erro, setErro] = useState('')

  async function carregar(silencioso = false) {
    if (!silencioso) setCarregando(true)

    setErro('')

    try {
      const lista = await get('/solicitacoes-produto')

      setSolicitacoes(
        Array.isArray(lista) ? lista : []
      )
    } catch (error) {
      setErro(
        error.message ||
        'Não foi possível carregar as solicitações.'
      )
    } finally {
      setCarregando(false)
    }
  }

  useEffect(() => {
    carregar()

    const intervalo = setInterval(() => {
      carregar(true)
    }, 5000)

    return () => clearInterval(intervalo)
  }, [user?.id, isAdmin])

  async function decidir(id, status) {
    if (processando !== null) return

    setProcessando(id)
    setErro('')

    try {
      await patch(`/solicitacoes-produto/${id}/decisao`, {
        status,
        resposta: respostas[id] || '',
      })

      await carregar(true)

    } catch (error) {
      setErro(
        error.message ||
        'Não foi possível processar a solicitação.'
      )
    } finally {
      setProcessando(null)
    }
  }

  function tituloSolicitacao(tipo) {
    switch (tipo) {
      case 'AUTORIZACAO_EDICAO':
        return 'Autorização de edição'

      case 'EXCLUSAO':
        return 'Exclusão solicitada'

      case 'ALTERACAO':
        return 'Alteração solicitada'

      default:
        return 'Solicitação de produto'
    }
  }

  function textoStatus(status) {
    switch (status) {
      case 'PENDENTE':
        return 'Pendente'

      case 'APROVADA':
        return 'Aprovada'

      case 'RECUSADA':
        return 'Recusada'

      case 'UTILIZADA':
        return 'Utilizada'

      default:
        return status
    }
  }

  const pendentes = solicitacoes.filter(
    item => item.status === 'PENDENTE'
  ).length

  return (
    <section>
      <div className="space-between mb-12">
        <h1>
          {isAdmin
            ? 'Solicitações'
            : 'Minhas solicitações'}
        </h1>

        <button
          className="btn btn-secondary"
          type="button"
          onClick={() => carregar()}
          disabled={carregando}
        >
          Atualizar
        </button>
      </div>

      <p className="muted">
        {isAdmin
          ? 'Gerencie as solicitações e autorizações dos funcionários.'
          : 'Acompanhe suas solicitações e autorizações de edição.'}
      </p>

      {isAdmin && (
        <div
          className="form-notice"
          style={{ marginBottom: 16 }}
        >
          {pendentes === 0
            ? 'Nenhuma solicitação pendente.'
            : `${pendentes} solicitação(ões) aguardando aprovação.`}
        </div>
      )}

      {erro && (
        <p
          className="form-notice form-notice-error"
          role="alert"
        >
          {erro}
        </p>
      )}

      {carregando ? (
        <p>Carregando solicitações...</p>
      ) : solicitacoes.length === 0 ? (
        <div className="card empty-state">
          <h3>Nenhuma solicitação</h3>

          <p className="muted">
            Não há solicitações para exibir.
          </p>
        </div>
      ) : (
        <div className="request-list">

          {solicitacoes.map(request => (
            <article
              className="card request-card"
              key={request.id}
            >
              <div className="space-between">

                <h2>
                  {tituloSolicitacao(request.tipo)}
                  {' · '}
                  {request.nomeProduto}
                </h2>

                <span
                  className={`request-status status-${request.status.toLowerCase()}`}
                  style={
                    request.status === 'UTILIZADA'
                      ? {
                          backgroundColor: '#e5e7eb',
                          color: '#374151'
                        }
                      : undefined
                  }
                >
                  {textoStatus(request.status)}
                </span>

              </div>

              <p>
                <strong>Funcionário:</strong>{' '}
                {request.nomeFuncionario}
              </p>

              <p>
                <strong>Justificativa:</strong>{' '}
                {request.justificativa}
              </p>

              {request.tipo === 'ALTERACAO' && (
                <p>
                  <strong>Proposta:</strong>{' '}
                  {request.nomeProposto};
                  estoque mínimo{' '}
                  {request.estoqueMinimoProposto ?? '—'};
                  validade{' '}
                  {request.dataValidadeProposta || '—'}.
                </p>
              )}

              {request.tipo === 'AUTORIZACAO_EDICAO' && (
                <div
                  className="form-notice"
                  style={{ marginTop: 12 }}
                >

                  {request.status === 'PENDENTE' && (
                    <p>
                      O funcionário aguarda autorização
                      para editar este produto.
                    </p>
                  )}

                  {request.status === 'APROVADA' && (
                    <p>
                      {isAdmin
                        ? 'O funcionário está autorizado a editar este produto uma única vez.'
                        : 'Autorização concedida! Acesse a página de produtos e clique em Editar.'}
                    </p>
                  )}

                  {request.status === 'UTILIZADA' && (
                    <p>
                      A autorização já foi utilizada.
                      Uma nova edição exige outra aprovação.
                    </p>
                  )}

                  {request.status === 'RECUSADA' && (
                    <p>
                      A autorização de edição foi recusada.
                    </p>
                  )}

                </div>
              )}

              <p className="muted">
                {request.dataHora
                  ? new Date(request.dataHora)
                      .toLocaleString('pt-BR')
                  : '—'}
              </p>

              {request.resposta && (
                <p>
                  <strong>Resposta:</strong>{' '}
                  {request.resposta}
                </p>
              )}

              {isAdmin && request.status === 'PENDENTE' && (
                <div className="request-decision">

                  <label htmlFor={`request-response-${request.id}`}>
                    Observação da decisão
                  </label>

                  <textarea
                    id={`request-response-${request.id}`}
                    value={respostas[request.id] || ''}
                    onChange={event =>
                      setRespostas(prev => ({
                        ...prev,
                        [request.id]: event.target.value
                      }))
                    }
                    maxLength={1000}
                    placeholder="Adicione uma observação..."
                    disabled={processando !== null}
                  />

                  <div className="space-between">

                    <button
                      className="btn btn-danger"
                      type="button"
                      disabled={processando !== null}
                      onClick={() =>
                        decidir(request.id, 'RECUSADA')
                      }
                    >
                      Recusar
                    </button>

                    <button
                      className="btn btn-primary"
                      type="button"
                      disabled={processando !== null}
                      onClick={() =>
                        decidir(request.id, 'APROVADA')
                      }
                    >
                      {processando === request.id
                        ? 'Processando...'
                        : request.tipo === 'AUTORIZACAO_EDICAO'
                          ? 'Autorizar edição'
                          : 'Aprovar'}
                    </button>

                  </div>
                </div>
              )}

            </article>
          ))}

        </div>
      )}
    </section>
  )
}