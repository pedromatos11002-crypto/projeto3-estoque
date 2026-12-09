package com.senac.estoque.service;

import com.senac.estoque.model.Movimentacao;
import com.senac.estoque.model.MotivoMovimentacao;
import com.senac.estoque.model.Produto;
import com.senac.estoque.model.TipoMovimentacao;
import com.senac.estoque.repository.MovimentacaoRepository;
import com.senac.estoque.repository.ProdutoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class MovimentacaoService {

    private final MovimentacaoRepository movimentacaoRepository;
    private final ProdutoRepository produtoRepository;

    public MovimentacaoService(MovimentacaoRepository movimentacaoRepository, ProdutoRepository produtoRepository) {
        this.movimentacaoRepository = movimentacaoRepository;
        this.produtoRepository = produtoRepository;
    }

    public List<Movimentacao> listarTodas() {
        return movimentacaoRepository.findAll();
    }

    public List<Movimentacao> listarPorUsuario(Long usuarioId) {
        return movimentacaoRepository.findByUsuarioIdOrderByDataDesc(usuarioId);
    }

    @Transactional
    public Movimentacao registrar(Movimentacao mov) {
        return registrar(mov, null);
    }

    @Transactional
    public Movimentacao registrar(Movimentacao mov, Long usuarioId) {
        if (mov.getProdutoId() == null) {
            throw new IllegalArgumentException("Selecione um produto.");
        }
        if (mov.getQuantidade() == null || mov.getQuantidade() <= 0) {
            throw new IllegalArgumentException("A quantidade deve ser maior que zero.");
        }
        if (mov.getTipo() == null) {
            throw new IllegalArgumentException("Selecione o tipo da movimentação.");
        }

        Produto produto = produtoRepository.findById(mov.getProdutoId())
                .orElseThrow(() -> new IllegalArgumentException("Produto não encontrado."));
        MotivoMovimentacao motivo = mov.getMotivo() == null ? MotivoMovimentacao.AJUSTE : mov.getMotivo();

        if (motivo == MotivoMovimentacao.VENDA && mov.getTipo() != TipoMovimentacao.SAIDA) {
            throw new IllegalArgumentException("Venda deve ser registrada como saída.");
        }
        if (motivo == MotivoMovimentacao.COMPRA && mov.getTipo() != TipoMovimentacao.ENTRADA) {
            throw new IllegalArgumentException("Compra deve ser registrada como entrada.");
        }
        if (motivo == MotivoMovimentacao.VENDA
                && (produto.getCustoCompraUnitario() == null || produto.getPrecoVendaUnitario() == null)) {
            throw new IllegalArgumentException("Produto sem custo de compra ou preço de venda cadastrado; complete os dados antes de registrar a venda.");
        }
        if (motivo == MotivoMovimentacao.VENDA
                && (produto.getCustoCompraUnitario().signum() < 0 || produto.getPrecoVendaUnitario().signum() < 0)) {
            throw new IllegalArgumentException("Os valores financeiros do produto não podem ser negativos.");
        }

        if (mov.getTipo() == TipoMovimentacao.SAIDA) {
            // Verifica estoque suficiente antes de dar saída
            if (produto.getQuantidadeEstoque() == null || produto.getQuantidadeEstoque() < mov.getQuantidade()) {
                throw new IllegalArgumentException("Estoque insuficiente. Estoque disponível: " + (produto.getQuantidadeEstoque() == null ? 0 : produto.getQuantidadeEstoque()));
            }
            produto.setQuantidadeEstoque(produto.getQuantidadeEstoque() - mov.getQuantidade());
        } else if (mov.getTipo() == TipoMovimentacao.ENTRADA) {
            // Soma a quantidade de entrada
            Integer atual = produto.getQuantidadeEstoque() == null ? 0 : produto.getQuantidadeEstoque();
            produto.setQuantidadeEstoque(atual + mov.getQuantidade());
        }

        produtoRepository.save(produto);

        mov.setMotivo(motivo);
        mov.setUsuarioId(usuarioId);
        mov.setNomeProdutoSnapshot(produto.getNome());
        mov.setCustoCompraUnitarioSnapshot(produto.getCustoCompraUnitario());
        mov.setPrecoVendaUnitarioSnapshot(produto.getPrecoVendaUnitario());
        mov.setData(LocalDateTime.now());
        return movimentacaoRepository.save(mov);
    }
}
