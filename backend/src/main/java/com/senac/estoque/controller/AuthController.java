package com.senac.estoque.controller;

import com.senac.estoque.dto.CadastroAdministradorRequest;
import com.senac.estoque.dto.PerfilUsuarioRequest;
import com.senac.estoque.dto.UsuarioResponse;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.repository.UsuarioRepository;
import com.senac.estoque.security.CadastroRateLimit;
import com.senac.estoque.security.JwtUtil;
import com.senac.estoque.security.LoginRateLimit;
import com.senac.estoque.security.TenantContext;
import com.senac.estoque.service.CadastroAdministradorService;
import com.senac.estoque.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String INVALID_CREDENTIALS = "E-mail ou senha inv\u00e1lidos.";
    private static final String LOGIN_LIMIT_MESSAGE = "Muitas tentativas de acesso. Aguarde alguns minutos e tente novamente.";
    private static final String REGISTRATION_MESSAGE = "Cadastro processado. Se j\u00e1 houver uma conta com esse e-mail, entre nela; caso contr\u00e1rio, fa\u00e7a login com os dados informados.";

    private final UsuarioService usuarioService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final UsuarioRepository usuarioRepository;
    private final com.senac.estoque.service.AuditoriaService auditoriaService;
    private final CadastroAdministradorService cadastroAdministradorService;
    private final CadastroRateLimit cadastroRateLimit;
    private final LoginRateLimit loginRateLimit;
    private final String dummyPasswordHash;

    public AuthController(UsuarioService usuarioService, BCryptPasswordEncoder passwordEncoder,
                          JwtUtil jwtUtil, UsuarioRepository usuarioRepository,
                          com.senac.estoque.service.AuditoriaService auditoriaService,
                          CadastroAdministradorService cadastroAdministradorService,
                          CadastroRateLimit cadastroRateLimit, LoginRateLimit loginRateLimit) {
        this.usuarioService = usuarioService;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
        this.cadastroAdministradorService = cadastroAdministradorService;
        this.cadastroRateLimit = cadastroRateLimit;
        this.loginRateLimit = loginRateLimit;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public static class LoginRequest {
        public String email;
        public String senha;
    }

    @PostMapping("/cadastro-administrador")
    public ResponseEntity<?> cadastrarAdministrador(@Valid @RequestBody CadastroAdministradorRequest request,
                                                     HttpServletRequest servletRequest) {
        cadastroRateLimit.verificar(servletRequest.getRemoteAddr());
        TenantContext.setBootstrapTenant();
        try {
            cadastroAdministradorService.cadastrar(request);
        } catch (DataIntegrityViolationException duplicateOrConcurrentRegistration) {
            // A concurrent duplicate receives the same response as an existing account.
        } finally {
            TenantContext.clear();
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", REGISTRATION_MESSAGE));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest req, HttpServletRequest servletRequest) {
        String email = req == null || req.email == null ? "" : req.email.trim().toLowerCase(Locale.ROOT);
        String senha = req == null || req.senha == null ? "" : req.senha;
        String address = servletRequest.getRemoteAddr();
        loginRateLimit.verificar(email, address);

        TenantContext.setBootstrapTenant();
        Usuario user;
        try {
            user = email.isBlank() ? null : usuarioService.porEmail(email).orElse(null);
        } finally {
            TenantContext.clear();
        }

        boolean senhaCorreta = passwordEncoder.matches(senha, user == null ? dummyPasswordHash : user.getSenha());
        String perfilNormalizado = user == null ? "" : JwtUtil.normalizeRole(user.getPerfil());
        boolean contaAutenticavel = user != null && user.isAtivo()
                && (perfilNormalizado.equals("ADMIN") || perfilNormalizado.equals("FUNCIONARIO"));
        if (!senhaCorreta || !contaAutenticavel) {
            boolean limitReached = loginRateLimit.registrarFalha(email, address);
            return ResponseEntity.status(limitReached ? HttpStatus.TOO_MANY_REQUESTS : HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", limitReached ? LOGIN_LIMIT_MESSAGE : INVALID_CREDENTIALS));
        }

        loginRateLimit.registrarSucesso(email, address);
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
