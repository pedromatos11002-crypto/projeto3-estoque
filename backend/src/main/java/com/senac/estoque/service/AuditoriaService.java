package com.senac.estoque.service;

import com.senac.estoque.model.RegistroAuditoria;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.repository.RegistroAuditoriaRepository;
import com.senac.estoque.repository.UsuarioRepository;
import com.senac.estoque.security.JwtUtil;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AuditoriaService {

    private final RegistroAuditoriaRepository auditoriaRepository;
    private final UsuarioRepository usuarioRepository;

    public AuditoriaService(RegistroAuditoriaRepository auditoriaRepository, UsuarioRepository usuarioRepository) {
        this.auditoriaRepository = auditoriaRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional
    public RegistroAuditoria registrar(Authentication authentication, String operacao, String tipo,
                                       Long registroId, String descricao) {
        Usuario actor = usuarioRepository.findByEmailIgnoreCase(authentication.getName())
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        RegistroAuditoria registro = new RegistroAuditoria();
        registro.setUsuarioId(actor.getId());
        registro.setNomeUsuario(actor.getNome());
        registro.setPerfil(JwtUtil.normalizeRole(actor.getPerfil()));
        registro.setOperacao(operacao);
        registro.setRegistroTipo(tipo);
        registro.setRegistroId(registroId);
        registro.setDescricao(descricao);
        registro.setDataHora(LocalDateTime.now());
        return auditoriaRepository.save(registro);
    }

    @Transactional(readOnly = true)
    public List<RegistroAuditoria> listar(Authentication authentication, Long usuarioIdFiltro) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
        if (admin) {
            return usuarioIdFiltro == null ? auditoriaRepository.findAllByOrderByDataHoraDesc()
                    : auditoriaRepository.findByUsuarioIdOrderByDataHoraDesc(usuarioIdFiltro);
        }
        Usuario actor = usuarioRepository.findByEmailIgnoreCase(authentication.getName())
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return auditoriaRepository.findByUsuarioIdOrderByDataHoraDesc(actor.getId());
    }
}
