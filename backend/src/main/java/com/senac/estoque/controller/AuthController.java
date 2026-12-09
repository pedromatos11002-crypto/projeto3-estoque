package com.senac.estoque.controller;

import com.senac.estoque.model.Usuario;
import com.senac.estoque.dto.UsuarioResponse;
import com.senac.estoque.dto.PerfilUsuarioRequest;
import com.senac.estoque.repository.UsuarioRepository;
import com.senac.estoque.security.JwtUtil;
import com.senac.estoque.service.UsuarioService;
import com.senac.estoque.service.CadastroAdministradorService;
import com.senac.estoque.dto.CadastroAdministradorRequest;
import com.senac.estoque.security.CadastroRateLimit;
import com.senac.estoque.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UsuarioService usuarioService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final UsuarioRepository usuarioRepository;
    private final com.senac.estoque.service.AuditoriaService auditoriaService;
    private final CadastroAdministradorService cadastroAdministradorService;

    public AuthController(UsuarioService usuarioService, BCryptPasswordEncoder passwordEncoder,
                          JwtUtil jwtUtil, UsuarioRepository usuarioRepository,
                          com.senac.estoque.service.AuditoriaService auditoriaService,
                          CadastroAdministradorService cadastroAdministradorService) {
        this.usuarioService = usuarioService;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
        this.cadastroAdministradorService = cadastroAdministradorService;
    }

    public static class LoginRequest {
        public String email;
        public String senha;
    }

    @PostMapping("/cadastro-administrador")
    public ResponseEntity<?> cadastrarAdministrador(@Valid @RequestBody CadastroAdministradorRequest request,
                                                     jakarta.servlet.http.HttpServletRequest servletRequest) {
        CadastroRateLimit.verificar(servletRequest.getRemoteAddr());
        TenantContext.setBootstrapTenant();
        try {
            cadastroAdministradorService.cadastrar(request);
        } finally {
            TenantContext.clear();
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("message", "Conta criada. Entre com seu e-mail e senha."));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest req) {
        if (req == null || req.email == null || req.senha == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "E-mail ou senha inválidos."));
        }
        TenantContext.setBootstrapTenant();
        Usuario user;
        try {
            user = usuarioService.porEmail(req.email.trim()).orElse(null);
        } finally {
            TenantContext.clear();
        }
        if (user == null || !passwordEncoder.matches(req.senha, user.getSenha())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "E-mail ou senha inválidos."));
        }
        if (!user.isAtivo()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Esta conta está desativada. Fale com o administrador."));
        }
        String perfilNormalizado = JwtUtil.normalizeRole(user.getPerfil());
        if (!perfilNormalizado.equals("ADMIN") && !perfilNormalizado.equals("FUNCIONARIO")) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "O perfil desta conta não é válido."));
        }
        String token = jwtUtil.generateToken(user.getEmail(), perfilNormalizado, user.getId(), user.getNome());
        return ResponseEntity.ok(Map.of("token", token, "user", UsuarioResponse.from(user)));
    }

    @GetMapping("/me")
    public UsuarioResponse me(Authentication authentication) {
        return usuarioRepository.findByEmailIgnoreCase(authentication.getName())
                .filter(Usuario::isAtivo)
                .map(UsuarioResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @PatchMapping("/me")
    public Map<String, Object> atualizarPerfil(@RequestBody PerfilUsuarioRequest request,
                                                Authentication authentication) {
        Usuario usuario = usuarioService.atualizarPerfil(authentication.getName(),
                request.nome(), request.email(), request.senha());
        var updatedAuthentication = new UsernamePasswordAuthenticationToken(usuario.getEmail(), null,
                AuthorityUtils.createAuthorityList("ROLE_" + JwtUtil.normalizeRole(usuario.getPerfil())));
        auditoriaService.registrar(updatedAuthentication, "ALTERACAO_PERFIL", "USUARIO", usuario.getId(),
                "Perfil atualizado.");
        String token = jwtUtil.generateToken(usuario.getEmail(), usuario.getPerfil(), usuario.getId(), usuario.getNome());
        return Map.of("token", token, "user", UsuarioResponse.from(usuario));
    }
}
