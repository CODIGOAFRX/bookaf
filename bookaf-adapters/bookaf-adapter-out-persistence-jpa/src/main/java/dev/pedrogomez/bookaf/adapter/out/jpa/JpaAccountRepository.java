package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.AccountEntity;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.AccountJpaRepository;
import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Cuentas en {@code accounts}, {@code account_positions} y {@code reservations}. {@link #save} sustituye todo. */
public final class JpaAccountRepository implements AccountRepository {

    private final JpaSupport jpa;
    private final AccountJpaRepository rows;

    public JpaAccountRepository(EntityManager em, PlatformTransactionManager transactionManager,
                                AccountJpaRepository rows) {
        this.jpa = new JpaSupport(em, transactionManager);
        this.rows = Objects.requireNonNull(rows, "rows");
    }

    @Override
    public Optional<Account> find(AccountId id) {
        Objects.requireNonNull(id, "id");
        return jpa.inTx(() -> rows.findById(id.value()).map(AccountMapper::toDomain));
    }

    @Override
    public void save(Account account) {
        Objects.requireNonNull(account, "account");
        jpa.inTx(() -> {
            EntityManager em = jpa.em();
            AccountEntity entity = em.find(AccountEntity.class, account.id().value());
            if (entity == null) {
                entity = new AccountEntity(account.id().value());
                AccountMapper.copyInto(entity, account);
                em.persist(entity);
            } else {
                AccountMapper.copyInto(entity, account);
            }
        });
    }

    @Override
    public List<Account> all() {
        return jpa.inTx(() -> rows.findAllByOrderByIdAsc().stream().map(AccountMapper::toDomain).toList());
    }

    @Override
    public void reset() {
        jpa.truncate("reservations", "account_positions", "accounts");
    }
}
