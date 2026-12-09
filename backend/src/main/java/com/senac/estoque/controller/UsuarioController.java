package com.senac.estoque.controller;

import com.senac.estoque.dto.FuncionarioRequest;
import com.senac.estoque.dto.UsuarioResponse;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.service.UsuarioService;
import com.senac.estoque.service.AuditoriaService;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/usuarios")
@CrossOrigin(origins = "*")
@PreAuthorize("hasRole('ADMIN')")
public class UsuarioController {

    private final UsuarioService usuarioService;
    private final AuditoriaService auditoriaService;

    public UsuarioController(UsuarioService usuarioService, AuditoriaService auditoriaService) {
        this.usuarioService = usuarioService;
        this.auditoriaService = auditoriaService;
    }

    @GetMapping
    public List<UsuarioResponse> listar() {
        return usuarioService.listarFuncionarios().stream().map(UsuarioResponse::from).toList();
    }

    @PostMapping
    public ResponseEntity<UsuarioResponse> criar(@RequestBody FuncionarioRequest request, Authentication authentication) {
        Usuario usuario = usuarioService.criarFuncionario(
                request.nome(), request.email(), request.senha(), request.permissoes());
        auditoriaService.registrar(authentication, "CADASTRO", "FUNCIONARIO", usuario.getId(),
                "Funcionário cadastrado: " + usuario.getNome());
        return ResponseEntity.created(URI.create("/api/usuarios/" + usuario.getId()))
                .body(UsuarioResponse.from(usuario));
    }

    @PutMapping("/{id}")
    public UsuarioResponse atualizar(@PathVariable Long id, @RequestBody FuncionarioRequest request,
                                     Authentication authentication) {
        Usuario usuario = usuarioService.atualizarFuncionario(id, request.nome(), request.email(), request.permissoes());
        auditoriaService.registrar(authentication, "ALTERACAO_PERMISSOES", "FUNCIONARIO", id,
                "Dados e permissões atualizados para " + usuario.getNome());
        return UsuarioResponse.from(usuario);
    }

    @PatchMapping("/{id}/status")
    public UsuarioResponse alterarStatus(@PathVariable Long id, @RequestBody Map<String, Boolean> body,
                                         Authentication authentication) {
        Boolean ativo = body.get("ativo");
        if (ativo == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Informe o novo status da conta.");
        }
        Usuario usuario = usuarioService.alterarStatus(id, ativo);
        auditoriaService.registrar(authentication, ativo ? "ATIVACAO" : "DESATIVACAO",
                "FUNCIONARIO", id, "Conta de " + usuario.getNome() + (ativo ? " ativada." : " desativada."));
        return UsuarioResponse.from(usuario);
    }

    @PatchMapping("/{id}/senha")
    public ResponseEntity<Void> redefinirSenha(@PathVariable Long id, @RequestBody Map<String, String> body,
                                               Authentication authentication) {
        Usuario usuario = usuarioService.buscarFuncionario(id);
        usuarioService.redefinirSenha(id, body.get("senha"));
        auditoriaService.registrar(authentication, "REDEFINICAO_SENHA", "FUNCIONARIO", id,
                "Senha redefinida para " + usuario.getNome());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> desativar(@PathVariable Long id, Authentication authentication) {
        Usuario usuario = usuarioService.alterarStatus(id, false);
        auditoriaService.registrar(authentication, "DESATIVACAO", "FUNCIONARIO", id,
                "Conta de " + usuario.getNome() + " desativada.");
        return ResponseEntity.noContent().build();
    }
}
