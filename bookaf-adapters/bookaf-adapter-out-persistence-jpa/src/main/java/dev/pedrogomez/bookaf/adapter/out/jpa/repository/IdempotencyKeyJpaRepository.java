package dev.pedrogomez.bookaf.adapter.out.jpa.repository;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.IdempotencyKeyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** Repositorio Spring Data interno del adaptador: no sale de este módulo. */
public interface IdempotencyKeyJpaRepository extends JpaRepository<IdempotencyKeyEntity, String> {
}
