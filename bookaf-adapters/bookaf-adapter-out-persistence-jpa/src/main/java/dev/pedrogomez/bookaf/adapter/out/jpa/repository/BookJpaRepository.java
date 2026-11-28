package dev.pedrogomez.bookaf.adapter.out.jpa.repository;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.BookEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/** Repositorio Spring Data interno del adaptador: no sale de este módulo. */
public interface BookJpaRepository extends JpaRepository<BookEntity, String> {

    @Query("select b.ticker from BookEntity b order by b.ticker")
    List<String> findAllTickers();
}
