package dev.pedrogomez.bookaf.adapter.out.jpa.repository;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.OrderEntity;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/** Repositorio Spring Data interno del adaptador: no sale de este módulo. */
public interface OrderJpaRepository extends JpaRepository<OrderEntity, String> {

    /** Órdenes del ticker en los estados indicados, de la más antigua a la más reciente. */
    @Query("select o from OrderEntity o where o.ticker = :ticker and o.status in :statuses order by o.sequence asc")
    List<OrderEntity> findOldestFirst(@Param("ticker") String ticker, @Param("statuses") Collection<String> statuses);

    /** Órdenes del ticker en los estados indicados, de la más reciente a la más antigua. */
    @Query("select o from OrderEntity o where o.ticker = :ticker and o.status in :statuses order by o.sequence desc")
    List<OrderEntity> findNewestFirst(@Param("ticker") String ticker, @Param("statuses") Collection<String> statuses,
                                      Limit limit);
}
