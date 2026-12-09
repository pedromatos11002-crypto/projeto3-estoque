package com.senac.estoque.repository;

import com.senac.estoque.model.SolicitacaoProduto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface SolicitacaoProdutoRepository extends JpaRepository<SolicitacaoProduto, Long> {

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