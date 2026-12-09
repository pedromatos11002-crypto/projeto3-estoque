package com.senac.estoque.service;

import com.senac.estoque.model.Produto;
import com.senac.estoque.repository.ProdutoRepository;
import com.senac.estoque.repository.CategoriaRepository;
import com.senac.estoque.repository.MovimentacaoRepository;
import com.senac.estoque.repository.SolicitacaoProdutoRepository;
import com.senac.estoque.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class ProdutoService {

    private final ProdutoRepository produtoRepository;
    private final CategoriaRepository categoriaRepository;
    private final MovimentacaoRepository movimentacaoRepository;
    private final SolicitacaoProdutoRepository solicitacaoRepository;

    public ProdutoService(ProdutoRepository produtoRepository, CategoriaRepository categoriaRepository,
                          MovimentacaoRepository movimentacaoRepository,
                          SolicitacaoProdutoRepository solicitacaoRepository) {
        this.produtoRepository = produtoRepository;
        this.categoriaRepository = categoriaRepository;
        this.movimentacaoRepository = movimentacaoRepository;
        this.solicitacaoRepository = solicitacaoRepository;
    }

    public List<Produto> listarTodos() {
        return produtoRepository.findAll();
    }

    public Produto buscarPorId(Long id) {
        return produtoRepository.findById(id).orElseThrow();
    }

    public Produto salvar(Produto produto) {
        validarValoresFinanceiros(produto);
        validarCategoriaDaEmpresa(produto);
        if (produto.getQuantidadeEstoque() == null) {
            produto.setQuantidadeEstoque(0);
        }
        produto.setPrecoUnitario(produto.getPrecoVendaUnitario().doubleValue());
        return produtoRepository.save(produto);
    }

    public Produto salvarFuncionario(Produto produto) {
        validarCategoriaDaEmpresa(produto);
        if (produto.getQuantidadeEstoque() != null && produto.getQuantidadeEstoque() < 0) {
            throw new IllegalArgumentException("A quantidade em estoque não pode ser negativa.");
        }
        if (produto.getEstoqueMinimo() != null && produto.getEstoqueMinimo() < 0) {
            throw new IllegalArgumentException("O estoque mínimo não pode ser negativo.");
        }
        produto.setCustoCompraUnitario(null);
        produto.setPrecoVendaUnitario(null);
        produto.setPrecoUnitario(null);
        if (produto.getQuantidadeEstoque() == null) {
            produto.setQuantidadeEstoque(0);
        }
        return produtoRepository.save(produto);
    }

    public Produto atualizar(Long id, Produto dados) {
        Produto produto = buscarPorId(id);
        validarCategoriaDaEmpresa(dados);
        produto.setNome(dados.getNome());
        produto.setDescricao(dados.getDescricao());
        validarValoresFinanceiros(dados);
        produto.setCustoCompraUnitario(dados.getCustoCompraUnitario());
        produto.setPrecoVendaUnitario(dados.getPrecoVendaUnitario());
        produto.setPrecoUnitario(dados.getPrecoVendaUnitario().doubleValue());
        // Atualiza a quantidade em estoque quando fornecida
        produto.setQuantidadeEstoque(dados.getQuantidadeEstoque());
        produto.setEstoqueMinimo(dados.getEstoqueMinimo());
        produto.setCategoriaId(dados.getCategoriaId());
        produto.setDataValidade(dados.getDataValidade());
        return produtoRepository.save(produto);
    }

    @Transactional
    public void excluir(Long id) {
        Produto produto = produtoRepository.findById(id).orElseThrow();
        Long empresaId = TenantContext.requireTenant();
        movimentacaoRepository.desassociarProduto(id, empresaId);
        solicitacaoRepository.desassociarProduto(id, empresaId);
        produtoRepository.delete(produto);
    }

    public BigDecimal calcularValorTotalEmEstoque() {
        BigDecimal total = BigDecimal.ZERO;
        for (Produto p : produtoRepository.findAll()) {
            if (p.getPrecoUnitario() != null && p.getQuantidadeEstoque() != null) {
                total = total.add(BigDecimal.valueOf(p.getPrecoUnitario())
                    .multiply(BigDecimal.valueOf(p.getQuantidadeEstoque())));
            }
        }
        return total;
    }

    private void validarValoresFinanceiros(Produto produto) {
        if (produto.getCustoCompraUnitario() == null || produto.getPrecoVendaUnitario() == null) {
            throw new IllegalArgumentException("Informe o custo de compra e o preço de venda.");
        }
        if (produto.getCustoCompraUnitario().signum() < 0 || produto.getPrecoVendaUnitario().signum() < 0) {
            throw new IllegalArgumentException("Os valores financeiros não podem ser negativos.");
        }
        if (produto.getQuantidadeEstoque() != null && produto.getQuantidadeEstoque() < 0) {
            throw new IllegalArgumentException("A quantidade em estoque não pode ser negativa.");
        }
        if (produto.getEstoqueMinimo() != null && produto.getEstoqueMinimo() < 0) {
            throw new IllegalArgumentException("O estoque mínimo não pode ser negativo.");
        }
    }

    private void validarCategoriaDaEmpresa(Produto produto) {
        if (produto.getCategoriaId() != null && !categoriaRepository.existsById(produto.getCategoriaId())) {
            throw new IllegalArgumentException("Categoria não encontrada nesta empresa.");
        }
    }

    public List<Produto> listarComEstoqueBaixo() {
        // BUG: usa "<" em vez de "<=". Um produto com quantidadeEstoque exatamente
        // igual ao estoqueMinimo nao aparece no alerta, mesmo estando no limite.
        return produtoRepository.findAll().stream()
                .filter(p -> p.getQuantidadeEstoque() != null && p.getEstoqueMinimo() != null
                        && p.getQuantidadeEstoque() <= p.getEstoqueMinimo())
                .toList();
    }
}
