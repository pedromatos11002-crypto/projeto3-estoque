package com.senac.estoque.service;

import com.senac.estoque.model.Categoria;
import com.senac.estoque.repository.CategoriaRepository;
import com.senac.estoque.repository.ProdutoRepository;
import com.senac.estoque.repository.SolicitacaoProdutoRepository;
import com.senac.estoque.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoriaService {

    private final CategoriaRepository categoriaRepository;
    private final ProdutoRepository produtoRepository;
    private final SolicitacaoProdutoRepository solicitacaoRepository;

    public CategoriaService(CategoriaRepository categoriaRepository, ProdutoRepository produtoRepository,
                            SolicitacaoProdutoRepository solicitacaoRepository) {
        this.categoriaRepository = categoriaRepository;
        this.produtoRepository = produtoRepository;
        this.solicitacaoRepository = solicitacaoRepository;
    }

    public List<Categoria> listarTodas() {
        return categoriaRepository.findAll();
    }

    public Categoria salvar(Categoria categoria) {
        return categoriaRepository.save(categoria);
    }

    public Categoria buscarPorId(Long id) {
        return categoriaRepository.findById(id).orElseThrow();
    }

    @Transactional
    public void excluir(Long id) {
        Long empresaId = TenantContext.requireTenant();
        produtoRepository.desassociarCategoria(id, empresaId);
        solicitacaoRepository.desassociarCategoriaProposta(id, empresaId);
        categoriaRepository.deleteById(id);
    }
}
