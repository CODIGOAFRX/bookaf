package dev.pedrogomez.bookaf.adapter.out.jpa.repository;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.TradeEntity;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Repositorio Spring Data interno del adaptador: no sale de este módulo. */
public interface TradeJpaRepository extends JpaRepository<TradeEntity, String> {

    List<TradeEntity> findByTickerOrderBySequenceDesc(String ticker, Limit limit);
}
