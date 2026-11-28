package dev.pedrogomez.bookaf.adapter.out.memory;

import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.shared.AccountId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Cuentas en memoria (copias profundas al guardar y al leer). */
public final class InMemoryAccountRepository implements AccountRepository {

    private final TransactionalMap<AccountId, Account> accounts;

    public InMemoryAccountRepository(InMemoryTransactionRunner tx) {
        this.accounts = new TransactionalMap<>(tx, Account::copy);
    }

    @Override
    public Optional<Account> find(AccountId id) {
        return accounts.get(Objects.requireNonNull(id, "id"));
    }

    @Override
    public void save(Account account) {
        accounts.put(account.id(), account);
    }

    @Override
    public List<Account> all() {
        return accounts.values();
    }

    @Override
    public void reset() {
        accounts.clear();
    }
}
