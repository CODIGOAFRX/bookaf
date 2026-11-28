package dev.pedrogomez.bookaf.adapter.out.jpa.repository;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.LedgerEntryEntity;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** Repositorio Spring Data interno del adaptador: no sale de este módulo. */
public interface LedgerEntryJpaRepository extends JpaRepository<LedgerEntryEntity, Long> {

    /** Último asiento (sin cargar sus apuntes): de él salen la siguiente secuencia y el hash previo. */
    Optional<LedgerEntryEntity> findFirstByOrderBySequenceDesc();

    /** Asientos más recientes primero; los apuntes se cargan por lotes al recorrerlos. */
    List<LedgerEntryEntity> findAllByOrderBySequenceDesc(Limit limit);

    /** Diario completo en orden de secuencia, con los apuntes en la misma consulta. */
    @Query("select e from LedgerEntryEntity e left join fetch e.postings order by e.sequence asc")
    List<LedgerEntryEntity> findAllWithPostings();
}
