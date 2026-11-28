package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.IdempotencyKeyEntity;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.IdempotencyKeyJpaRepository;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.StoredResult;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

import java.util.Objects;
import java.util.Optional;

/** Claves de idempotencia en {@code idempotency_keys}; el resultado se guarda como JSON ({@code jsonb}). */
public final class JpaIdempotencyStore implements IdempotencyStore {

    private final JpaSupport jpa;
    private final IdempotencyKeyJpaRepository rows;
    private final SubmitOrderResultJson json;
    private final ClockPort clock;

    public JpaIdempotencyStore(EntityManager em, PlatformTransactionManager transactionManager,
                               IdempotencyKeyJpaRepository rows, JsonMapper mapper, ClockPort clock) {
        this.jpa = new JpaSupport(em, transactionManager);
        this.rows = Objects.requireNonNull(rows, "rows");
        this.json = new SubmitOrderResultJson(Objects.requireNonNull(mapper, "mapper"));
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Optional<StoredResult> find(String key) {
        Objects.requireNonNull(key, "key");
        return jpa.inTx(() -> rows.findById(key)
                .map(row -> new StoredResult(row.getFingerprint(), json.read(row.getResult()))));
    }

    @Override
    public void save(String key, String fingerprint, SubmitOrderResult result) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(fingerprint, "fingerprint");
        Objects.requireNonNull(result, "result");
        String serialized = json.write(result);
        jpa.inTx(() -> {
            EntityManager em = jpa.em();
            IdempotencyKeyEntity row = em.find(IdempotencyKeyEntity.class, key);
            if (row == null) {
                em.persist(new IdempotencyKeyEntity(key, fingerprint, serialized, clock.now()));
            } else {
                row.replace(fingerprint, serialized);
            }
        });
    }

    @Override
    public void reset() {
        jpa.truncate("idempotency_keys");
    }
}
