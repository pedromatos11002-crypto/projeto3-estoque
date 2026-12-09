package com.senac.estoque.controller;

import com.senac.estoque.model.Movimentacao;
import com.senac.estoque.dto.MovimentacaoResponse;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.repository.UsuarioRepository;
import com.senac.estoque.service.MovimentacaoService;
import com.senac.estoque.service.AuditoriaService;
import com.senac.estoque.service.NotificacaoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;

@RestController
@RequestMapping("/api/movimentacoes")
@CrossOrigin(origins = "*")
public class MovimentacaoController {

    private final MovimentacaoService movimentacaoService;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;
    private final NotificacaoService notificacaoService;

    public MovimentacaoController(MovimentacaoService movimentacaoService, UsuarioRepository usuarioRepository,
                                  AuditoriaService auditoriaService, NotificacaoService notificacaoService) {
        this.movimentacaoService = movimentacaoService;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
        this.notificacaoService = notificacaoService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or @accessService.hasPermission(authentication, 'CONSULTAR_HISTORICO_PROPRIO')")
    public List<MovimentacaoResponse> listar(Authentication authentication) {
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
        List<Movimentacao> lista = admin ? movimentacaoService.listarTodas()
                : movimentacaoService.listarPorUsuario(usuario.getId());
        return lista.stream().map(movimentacao -> MovimentacaoResponse.from(movimentacao, admin)).toList();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or @accessService.hasPermission(authentication, 'MOVIMENTACAO_REGISTRAR')")
    public ResponseEntity<?> registrar(@RequestBody Movimentacao movimentacao, Authentication authentication) {
        try {
            Usuario usuario = usuarioRepository.findByEmailIgnoreCase(authentication.getName()).orElseThrow();
            boolean admin = authentication.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
            Movimentacao m = movimentacaoService.registrar(movimentacao, usuario.getId());
            String atividade = m.getMotivo() == null ? "MOVIMENTACAO" : m.getMotivo().name();
            auditoriaService.registrar(authentication, atividade, "MOVIMENTACAO", m.getId(),
                    m.getNomeProdutoSnapshot() + " · " + m.getTipo().name() + " · " + m.getQuantidade());
            if (m.getMotivo() != null && m.getMotivo().name().equals("PERDA")) {
                notificacaoService.notificarAdmins("PERDA_REGISTRADA", "Perda registrada",
                        usuario.getNome() + " registrou perda de " + m.getQuantidade() + " unidade(s) de "
                                + m.getNomeProdutoSnapshot() + ".", m.getId());
            }
            return ResponseEntity.ok(MovimentacaoResponse.from(m, admin));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", ex.getMessage()));
        }
    }
}
