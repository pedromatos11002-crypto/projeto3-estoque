package com.senac.estoque.repository;

import com.senac.estoque.model.SolicitacaoProduto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface SolicitacaoProdutoRepository extends JpaRepository<SolicitacaoProduto, Long> {

    @Modifying
    @Query("update SolicitacaoProduto s set s.produtoId = null where s.produtoId = :produtoId and s.empresaId = :empresaId")
    int desassociarProduto(@Param("produtoId") Long produtoId, @Param("empresaId") Long empresaId);

    @Modifying
    @Query("update SolicitacaoProduto s set s.categoriaIdProposta = null where s.categoriaIdProposta = :categoriaId and s.empresaId = :empresaId")
    int desassociarCategoriaProposta(@Param("categoriaId") Long categoriaId, @Param("empresaId") Long empresaId);

    List<SolicitacaoProduto> findAllByOrderByDataHoraDesc();

    List<SolicitacaoProduto> findByFuncionarioIdOrderByDataHoraDesc(Long funcionarioId);

    List<SolicitacaoProduto> findByStatusOrderByDataHoraDesc(String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select solicitacao from SolicitacaoProduto solicitacao where solicitacao.id = :id")
    Optional<SolicitacaoProduto> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<SolicitacaoProduto> findByFuncionarioIdAndProdutoIdAndTipoAndStatusOrderByDataHoraDesc(
            Long funcionarioId,
            Long produtoId,
            String tipo,
            String status);
}
