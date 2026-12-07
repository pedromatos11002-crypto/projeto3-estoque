package com.senac.estoque.service;

import com.senac.estoque.model.Movimentacao;
import com.senac.estoque.model.MotivoMovimentacao;
import com.senac.estoque.model.Produto;
import com.senac.estoque.model.TipoMovimentacao;
import com.senac.estoque.repository.MovimentacaoRepository;
import com.senac.estoque.repository.ProdutoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MovimentacaoServiceTest {

    @Mock
    private MovimentacaoRepository movimentacaoRepository;

    @Mock
    private ProdutoRepository produtoRepository;

    private MovimentacaoService service;

    @BeforeEach
    void setUp() {
        service = new MovimentacaoService(movimentacaoRepository, produtoRepository);
    }

    @Test
    void vendaRegistraSnapshotsEAtualizaEstoque() {
        Produto produto = produtoCompleto();
        when(produtoRepository.findById(1L)).thenReturn(Optional.of(produto));
        when(movimentacaoRepository.save(any(Movimentacao.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        Movimentacao venda = novaSaida(MotivoMovimentacao.VENDA);

        Movimentacao registrada = service.registrar(venda);

        assertEquals(7, produto.getQuantidadeEstoque());
        assertEquals("Mouse", registrada.getNomeProdutoSnapshot());
        assertEquals(new BigDecimal("8.00"), registrada.getCustoCompraUnitarioSnapshot());
        assertEquals(new BigDecimal("15.00"), registrada.getPrecoVendaUnitarioSnapshot());
        assertNotNull(registrada.getData());
        verify(produtoRepository).save(produto);
    }

    @Test
    void saidaSemMotivoETratadaComoAjuste() {
        Produto produto = new Produto();
        produto.setId(1L);
        produto.setNome("Produto antigo");
        produto.setQuantidadeEstoque(10);
        when(produtoRepository.findById(1L)).thenReturn(Optional.of(produto));
        when(movimentacaoRepository.save(any(Movimentacao.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        Movimentacao saida = novaSaida(null);

        Movimentacao registrada = service.registrar(saida);

        assertEquals(MotivoMovimentacao.AJUSTE, registrada.getMotivo());
        assertEquals(7, produto.getQuantidadeEstoque());
        assertNull(registrada.getCustoCompraUnitarioSnapshot());
    }

    @Test
    void naoRegistraVendaSemDadosFinanceiros() {
        Produto produto = new Produto();
        produto.setId(1L);
        produto.setQuantidadeEstoque(10);
        when(produtoRepository.findById(1L)).thenReturn(Optional.of(produto));

        assertThrows(IllegalArgumentException.class,
                () -> service.registrar(novaSaida(MotivoMovimentacao.VENDA)));

        verify(movimentacaoRepository, never()).save(any(Movimentacao.class));
        verify(produtoRepository, never()).save(any(Produto.class));
    }

    private Produto produtoCompleto() {
        Produto produto = new Produto();
        produto.setId(1L);
        produto.setNome("Mouse");
        produto.setQuantidadeEstoque(10);
        produto.setCustoCompraUnitario(new BigDecimal("8.00"));
        produto.setPrecoVendaUnitario(new BigDecimal("15.00"));
        return produto;
    }

    private Movimentacao novaSaida(MotivoMovimentacao motivo) {
        Movimentacao movimentacao = new Movimentacao();
        movimentacao.setProdutoId(1L);
        movimentacao.setTipo(TipoMovimentacao.SAIDA);
        movimentacao.setMotivo(motivo);
        movimentacao.setQuantidade(3);
        return movimentacao;
    }
}