import { useEffect, useState } from 'react'
import { get, put } from '../services/api'

const initialConfig = {
  nomeComercio: '',
  documento: '',
  emailContato: '',
  telefone: '',
  estoqueBaixoPadrao: 5,
  diasAlertaValidade: 30,
}

export default function ConfiguracoesSistema() {
  const [config, setConfig] = useState(initialConfig)
  const [carregando, setCarregando] = useState(true)
  const [salvando, setSalvando] = useState(false)
  const [mensagem, setMensagem] = useState('')
  const [erro, setErro] = useState('')

  useEffect(() => {
    let active = true
    get('/configuracoes/sistema')
      .then((response) => {
        if (active) setConfig({ ...initialConfig, ...response })
      })
      .catch((error) => {
        if (active) setErro(error.message || 'Não foi possível carregar as configurações.')
      })
      .finally(() => {
        if (active) setCarregando(false)
      })
    return () => { active = false }
  }, [])

  function atualizarCampo(event) {
    const { name, value } = event.target
    setConfig((current) => ({ ...current, [name]: value }))
  }

  async function salvar(event) {
    event.preventDefault()
    setErro('')
    setMensagem('')
    setSalvando(true)
    try {
      const saved = await put('/configuracoes/sistema', {
        ...config,
        estoqueBaixoPadrao: Number(config.estoqueBaixoPadrao),
        diasAlertaValidade: Number(config.diasAlertaValidade),
      })
      setConfig({ ...initialConfig, ...saved })
      setMensagem('Configurações salvas.')
    } catch (error) {
      setErro(error.message || 'Não foi possível salvar as configurações.')
    } finally {
      setSalvando(false)
    }
  }

  if (carregando) return <p role="status">Carregando configurações...</p>

  return (
    <section>
      <h1>Configurações do sistema</h1>
      <p className="muted">Identidade do comércio e regras dos alertas operacionais.</p>
      {erro && <p className="form-notice form-notice-error" role="alert">{erro}</p>}
      {mensagem && <p className="form-notice" role="status">{mensagem}</p>}
      <form className="card form-card" onSubmit={salvar}>
        <h2>Identidade do comércio</h2>
        <div className="field">
          <label htmlFor="store-name">Nome do comércio</label>
          <input id="store-name" name="nomeComercio" value={config.nomeComercio} onChange={atualizarCampo} maxLength={120} required />
        </div>
        <div className="field">
          <label htmlFor="store-document">Documento (opcional)</label>
          <input id="store-document" name="documento" value={config.documento || ''} onChange={atualizarCampo} maxLength={32} />
        </div>
        <div className="field">
          <label htmlFor="store-email">E-mail de contato</label>
          <input id="store-email" name="emailContato" type="email" autoComplete="email" value={config.emailContato || ''} onChange={atualizarCampo} maxLength={255} />
        </div>
        <div className="field">
          <label htmlFor="store-phone">Telefone</label>
          <input id="store-phone" name="telefone" type="tel" autoComplete="tel" value={config.telefone || ''} onChange={atualizarCampo} maxLength={40} />
        </div>

        <h2>Regras operacionais</h2>
        <div className="field">
          <label htmlFor="low-stock-default">Estoque baixo padrão</label>
          <input id="low-stock-default" name="estoqueBaixoPadrao" type="number" min="0" max="10000" step="1" value={config.estoqueBaixoPadrao} onChange={atualizarCampo} required />
          <small className="muted">Usado quando o produto não tiver um estoque mínimo próprio.</small>
        </div>
        <div className="field">
          <label htmlFor="expiry-alert-days">Avisar sobre validade próxima (dias)</label>
          <input id="expiry-alert-days" name="diasAlertaValidade" type="number" min="0" max="365" step="1" value={config.diasAlertaValidade} onChange={atualizarCampo} required />
          <small className="muted">Use 0 para desativar alertas de validade.</small>
        </div>
        <button className="btn btn-primary" type="submit" disabled={salvando}>
          {salvando ? 'Salvando...' : 'Salvar configurações'}
        </button>
      </form>
    </section>
  )
}
