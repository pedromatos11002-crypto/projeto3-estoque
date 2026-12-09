package com.senac.estoque.service;

import com.senac.estoque.dto.SolicitacaoProdutoRequest;
import com.senac.estoque.model.Produto;
import com.senac.estoque.model.SolicitacaoProduto;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.repository.CategoriaRepository;
import com.senac.estoque.repository.ProdutoRepository;
import com.senac.estoque.repository.SolicitacaoProdutoRepository;
import com.senac.estoque.repository.UsuarioRepository;
import com.senac.estoque.repository.MovimentacaoRepository;
import com.senac.estoque.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class SolicitacaoProdutoService {

    private final SolicitacaoProdutoRepository solicitacaoRepository;
    private final ProdutoRepository produtoRepository;
    private final CategoriaRepository categoriaRepository;
    private final UsuarioRepository usuarioRepository;
    private final NotificacaoService notificacaoService;
    private final MovimentacaoRepository movimentacaoRepository;

    public SolicitacaoProdutoService(
            SolicitacaoProdutoRepository solicitacaoRepository,
            ProdutoRepository produtoRepository,
            CategoriaRepository categoriaRepository,
            UsuarioRepository usuarioRepository,
            NotificacaoService notificacaoService,
            MovimentacaoRepository movimentacaoRepository) {

        this.solicitacaoRepository = solicitacaoRepository;
        this.produtoRepository = produtoRepository;
        this.categoriaRepository = categoriaRepository;
        this.usuarioRepository = usuarioRepository;
        this.notificacaoService = notificacaoService;
        this.movimentacaoRepository = movimentacaoRepository;
    }

    @Transactional
    public SolicitacaoProduto criar(Long funcionarioId, SolicitacaoProdutoRequest request) {

        validarTexto(request.tipo(), 30, "Informe o tipo de solicitação.");

        String tipo = request.tipo().trim().toUpperCase(Locale.ROOT);

        if (!tipo.equals("ALTERACAO")
                && !tipo.equals("EXCLUSAO")
                && !tipo.equals("AUTORIZACAO_EDICAO")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Tipo de solicitação inválido.");
        }

        validarTexto(request.justificativa(), 1000, "Informe uma justificativa.");

        Produto produto = produtoRepository.findById(request.produtoId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Produto não encontrado."));

        Usuario funcionario = usuarioRepository.findById(funcionarioId)
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));

        if (tipo.equals("AUTORIZACAO_EDICAO")) {

            boolean existente = solicitacaoRepository
                    .findByFuncionarioIdOrderByDataHoraDesc(funcionarioId)
                    .stream()
                    .anyMatch(s -> produto.getId().equals(s.getProdutoId())
                            && "AUTORIZACAO_EDICAO".equals(s.getTipo())
                            && ("PENDENTE".equals(s.getStatus())
                            || "APROVADA".equals(s.getStatus())));

            if (existente) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Já existe uma solicitação ou autorização ativa para este produto.");
            }
        }

        SolicitacaoProduto solicitacao = new SolicitacaoProduto();

        solicitacao.setFuncionarioId(funcionarioId);
        solicitacao.setNomeFuncionario(funcionario.getNome());
        solicitacao.setProdutoId(produto.getId());
        solicitacao.setNomeProduto(produto.getNome());
        solicitacao.setTipo(tipo);
        solicitacao.setJustificativa(request.justificativa().trim());

        if (tipo.equals("ALTERACAO")) {

            validarTexto(request.nome(), 255, "Informe o nome proposto do produto.");

            if (request.estoqueMinimo() != null && request.estoqueMinimo() < 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "O estoque mínimo não pode ser negativo.");
            }

            if (request.categoriaId() != null
                    && !categoriaRepository.existsById(request.categoriaId())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "A categoria informada não existe.");
            }

            solicitacao.setNomeProposto(request.nome().trim());
            solicitacao.setDescricaoProposta(request.descricao());
            solicitacao.setEstoqueMinimoProposto(request.estoqueMinimo());
            solicitacao.setCategoriaIdProposta(request.categoriaId());
            solicitacao.setDataValidadeProposta(request.dataValidade());
        }

        solicitacao.setStatus("PENDENTE");
        solicitacao.setDataHora(LocalDateTime.now());

        SolicitacaoProduto salva = solicitacaoRepository.save(solicitacao);

        notificacaoService.notificarAdmins(
                "SOLICITACAO_PENDENTE",
                "Solicitação de produto pendente",
                funcionario.getNome() + " enviou uma solicitação para " + produto.getNome(),
                salva.getId());

        return salva;
    }

    @Transactional(readOnly = true)
    public List<SolicitacaoProduto> listar(Long actorId, boolean admin) {

        return admin
                ? solicitacaoRepository.findAllByOrderByDataHoraDesc()
                : solicitacaoRepository.findByFuncionarioIdOrderByDataHoraDesc(actorId);
    }

    @Transactional
    public SolicitacaoProduto decidir(
            Long id, Long administradorId, String status, String resposta) {

        String decisao = status == null
                ? ""
                : status.trim().toUpperCase(Locale.ROOT);

        if (!decisao.equals("APROVADA") && !decisao.equals("RECUSADA")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A decisão deve ser APROVADA ou RECUSADA.");
        }

        SolicitacaoProduto solicitacao = solicitacaoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Solicitação não encontrada."));

        if (!solicitacao.getStatus().equals("PENDENTE")) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Esta solicitação já foi analisada.");
        }

        if (decisao.equals("APROVADA")) {

            Produto produto = produtoRepository.findById(solicitacao.getProdutoId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.CONFLICT, "O produto não existe mais."));

            if (solicitacao.getTipo().equals("EXCLUSAO")) {
                Long empresaId = TenantContext.requireTenant();
                movimentacaoRepository.desassociarProduto(produto.getId(), empresaId);
                solicitacaoRepository.desassociarProduto(produto.getId(), empresaId);
                solicitacao.setProdutoId(null);
                produtoRepository.delete(produto);

            } else if (solicitacao.getTipo().equals("ALTERACAO")) {

                if (solicitacao.getCategoriaIdProposta() != null
                        && !categoriaRepository.existsById(solicitacao.getCategoriaIdProposta())) {

                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "A categoria proposta não existe mais.");
                }

                produto.setNome(solicitacao.getNomeProposto());
                produto.setDescricao(solicitacao.getDescricaoProposta());
                produto.setEstoqueMinimo(solicitacao.getEstoqueMinimoProposto());
                produto.setCategoriaId(solicitacao.getCategoriaIdProposta());
                produto.setDataValidade(solicitacao.getDataValidadeProposta());

                produtoRepository.save(produto);
            }

            // AUTORIZACAO_EDICAO apenas libera a edição.
            // Nenhum dado do produto é alterado nesta etapa.
        }

        solicitacao.setStatus(decisao);
        solicitacao.setAdministradorId(administradorId);
        solicitacao.setResposta(resposta == null ? null : resposta.trim());
        solicitacao.setDataRevisao(LocalDateTime.now());

        SolicitacaoProduto salva = solicitacaoRepository.save(solicitacao);

        String mensagem = "A solicitação para "
                + solicitacao.getNomeProduto()
                + " foi " + decisao.toLowerCase(Locale.ROOT) + ".";

        if ("AUTORIZACAO_EDICAO".equals(solicitacao.getTipo())
                && "APROVADA".equals(decisao)) {

            mensagem = "Você recebeu autorização para editar o produto "
                    + solicitacao.getNomeProduto() + " uma única vez.";
        }

        if (resposta != null && !resposta.isBlank()) {
            mensagem += " Resposta: " + resposta.trim();
        }

        notificacaoService.notificarUsuario(
                solicitacao.getFuncionarioId(),
                decisao.equals("APROVADA")
                        ? "SOLICITACAO_APROVADA"
                        : "SOLICITACAO_RECUSADA",
                "Solicitação " + decisao.toLowerCase(Locale.ROOT),
                mensagem,
                salva.getId());

        return salva;
    }

    @Transactional(readOnly = true)
    public boolean possuiAutorizacaoEdicao(Long funcionarioId, Long produtoId) {

        return solicitacaoRepository
                .findByFuncionarioIdOrderByDataHoraDesc(funcionarioId)
                .stream()
                .anyMatch(s -> produtoId.equals(s.getProdutoId())
                        && "AUTORIZACAO_EDICAO".equals(s.getTipo())
                        && "APROVADA".equals(s.getStatus()));
    }

    @Transactional
    public Produto editarComAutorizacao(
            Long funcionarioId, Long produtoId, Produto dados) {

        Usuario funcionario = usuarioRepository.findById(funcionarioId)
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));

        List<SolicitacaoProduto> autorizacoes = solicitacaoRepository
                .findByFuncionarioIdAndProdutoIdAndTipoAndStatusOrderByDataHoraDesc(
                        funcionarioId,
                        produtoId,
                        "AUTORIZACAO_EDICAO",
                        "APROVADA");

        if (autorizacoes.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Você não possui autorização para editar este produto.");
        }

        Produto produto = produtoRepository.findById(produtoId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Produto não encontrado."));

        validarTexto(dados.getNome(), 255, "Informe o nome do produto.");

        if (dados.getEstoqueMinimo() != null && dados.getEstoqueMinimo() < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O estoque mínimo não pode ser negativo.");
        }

        if (dados.getCategoriaId() != null
                && !categoriaRepository.existsById(dados.getCategoriaId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Categoria inválida.");
        }

        produto.setNome(dados.getNome().trim());
        produto.setDescricao(dados.getDescricao());
        produto.setEstoqueMinimo(dados.getEstoqueMinimo());
        produto.setCategoriaId(dados.getCategoriaId());
        produto.setDataValidade(dados.getDataValidade());

        // Preserva preços, custos e quantidade em estoque.

        Produto atualizado = produtoRepository.save(produto);

        for (SolicitacaoProduto autorizacao : autorizacoes) {
            autorizacao.setStatus("UTILIZADA");
            solicitacaoRepository.save(autorizacao);
        }

        notificacaoService.notificarAdmins(
                "AUTORIZACAO_UTILIZADA",
                "Produto editado pelo funcionário",
                funcionario.getNome() + " editou o produto " + atualizado.getNome(),
                autorizacoes.get(0).getId());

        return atualizado;
    }

    private void validarTexto(String valor, int max, String mensagem) {

        if (valor == null || valor.isBlank() || valor.length() > max) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, mensagem);
        }
    }
}
