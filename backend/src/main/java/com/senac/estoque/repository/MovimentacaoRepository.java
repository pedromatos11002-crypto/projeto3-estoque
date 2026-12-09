package com.senac.estoque.repository;

import com.senac.estoque.model.Movimentacao;
import com.senac.estoque.model.TipoMovimentacao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface MovimentacaoRepository extends JpaRepository<Movimentacao, Long> {
    List<Movimentacao> findByProdutoId(Long produtoId);
    List<Movimentacao> findByUsuarioIdOrderByDataDesc(Long usuarioId);
    List<Movimentacao> findByTipoAndDataGreaterThanEqualAndDataLessThan(
            TipoMovimentacao tipo, LocalDateTime inicio, LocalDateTime fimExclusivo);
}
