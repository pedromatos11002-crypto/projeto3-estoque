import { get } from './api'

export async function getResultadoFinanceiro(path) {
  const resposta = await get(path)
  if (!resposta || typeof resposta !== 'object' || Array.isArray(resposta)) {
    throw new Error('O backend retornou um resumo financeiro inválido.')
  }

  const supportsLossAccounting =
    typeof resposta.perdasMercadorias === 'number'
    && typeof resposta.quantidadePerdida === 'number'
    && typeof resposta.quantidadePerdasSemCustoHistorico === 'number'
    && Array.isArray(resposta.produtosPerdidos)

  return {
    ...resposta,
    supportsSalesDetails: Array.isArray(resposta.produtosVendidos),
    produtosVendidos: Array.isArray(resposta.produtosVendidos) ? resposta.produtosVendidos : [],
    produtosPerdidos: Array.isArray(resposta.produtosPerdidos) ? resposta.produtosPerdidos : [],
    supportsLossAccounting,
  }
}