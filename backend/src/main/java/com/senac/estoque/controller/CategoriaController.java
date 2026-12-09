package com.senac.estoque.controller;

import com.senac.estoque.model.Categoria;
import com.senac.estoque.service.CategoriaService;
import com.senac.estoque.service.AuditoriaService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/categorias")
@CrossOrigin(origins = "*")
public class CategoriaController {

    private final CategoriaService categoriaService;
    private final AuditoriaService auditoriaService;

    public CategoriaController(CategoriaService categoriaService, AuditoriaService auditoriaService) {
        this.categoriaService = categoriaService;
        this.auditoriaService = auditoriaService;
    }

    @GetMapping
    public List<Categoria> listar() {
        return categoriaService.listarTodas();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Categoria criar(@RequestBody Categoria categoria, Authentication authentication) {
        Categoria salva = categoriaService.salvar(categoria);
        auditoriaService.registrar(authentication, "CADASTRO", "CATEGORIA", salva.getId(),
                "Categoria cadastrada: " + salva.getNome());
        return salva;
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void excluir(@PathVariable Long id, Authentication authentication) {
        Categoria categoria = categoriaService.buscarPorId(id);
        categoriaService.excluir(id);
        auditoriaService.registrar(authentication, "EXCLUSAO", "CATEGORIA", id,
                "Categoria excluída: " + categoria.getNome());
    }
}
