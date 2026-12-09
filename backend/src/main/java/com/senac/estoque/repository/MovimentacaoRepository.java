package com.senac.estoque.repository;

import com.senac.estoque.model.Movimentacao;
import com.senac.estoque.model.TipoMovimentacao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface MovimentacaoRepository extends JpaRepository<Movimentacao, Long> {
    @Modifying
    @Query("update Movimentacao m set m.produtoId = null where m.produtoId = :produtoId and m.empresaId = :empresaId")
    int desassociarProduto(@Param("produtoId") Long produtoId, @Param("empresaId") Long empresaId);

    List<Movimentacao> findByProdutoId(Long produtoId);
    List<Movimentacao> findByTipoAndDataGreaterThanEqualAndDataLessThan(
            TipoMovimentacao tipo, LocalDateTime inicio, LocalDateTime fimExclusivo);
}
