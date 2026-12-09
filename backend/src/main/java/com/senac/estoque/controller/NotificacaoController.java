package com.senac.estoque.controller;

import com.senac.estoque.dto.NotificacaoResponse;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.repository.ProdutoRepository;
import com.senac.estoque.repository.UsuarioRepository;
import com.senac.estoque.service.ConfiguracaoSistemaService;
import com.senac.estoque.service.NotificacaoService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;

@RestController
@RequestMapping("/api/notificacoes")
public class NotificacaoController {

    private final NotificacaoService notificacaoService;
    private final ConfiguracaoSistemaService configuracaoService;
    private final ProdutoRepository produtoRepository;
    private final UsuarioRepository usuarioRepository;

    public NotificacaoController(NotificacaoService notificacaoService, ConfiguracaoSistemaService configuracaoService,
                                 ProdutoRepository produtoRepository, UsuarioRepository usuarioRepository) {
        this.notificacaoService = notificacaoService;
        this.configuracaoService = configuracaoService;
        this.produtoRepository = produtoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @GetMapping
    public List<NotificacaoResponse> listar(Authentication authentication) {
        Usuario user = usuarioRepository.findByEmailIgnoreCase(authentication.getName())
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var config = configuracaoService.obter();
        List<NotificacaoResponse> result = new ArrayList<>(notificacaoService.listar(user.getId()).stream()
                .map(NotificacaoResponse::from).toList());
        LocalDate hoje = LocalDate.now();
        produtoRepository.findAll().forEach(produto -> {
            int estoqueMinimo = produto.getEstoqueMinimo() == null
                    ? config.getEstoqueBaixoPadrao() : produto.getEstoqueMinimo();
            if (produto.getQuantidadeEstoque() != null && produto.getQuantidadeEstoque() <= estoqueMinimo) {
                result.add(NotificacaoResponse.operacional("ESTOQUE_BAIXO", "Estoque baixo",
                        produto.getNome() + ": " + produto.getQuantidadeEstoque() + " unidades disponíveis.",
                        LocalDateTime.now(), "/produtos"));
            }
            if (config.getDiasAlertaValidade() > 0 && produto.getDataValidade() != null
                    && !produto.getDataValidade().isBefore(hoje)
                    && !produto.getDataValidade().isAfter(hoje.plusDays(config.getDiasAlertaValidade()))) {
                result.add(NotificacaoResponse.operacional("PROXIMO_VENCIMENTO", "Produto próximo do vencimento",
                        produto.getNome() + " vence em " + produto.getDataValidade() + ".",
                        LocalDateTime.now(), "/produtos"));
            }
        });
        return result.stream().sorted(Comparator.comparing(NotificacaoResponse::dataHora).reversed()).toList();
    }

    @PatchMapping("/{id}/lida")
    public void marcarComoLida(@PathVariable Long id, Authentication authentication) {
        Usuario user = usuarioRepository.findByEmailIgnoreCase(authentication.getName())
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        notificacaoService.marcarComoLida(id, user.getId());
    }
}
