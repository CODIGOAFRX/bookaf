package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.shared.AccountId;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public final class FakeAccountRepository implements AccountRepository, TxParticipant {

    private Map<AccountId, Account> accounts = new TreeMap<>();

    @Override
    public Optional<Account> find(AccountId id) {
        return Optional.ofNullable(accounts.get(id)).map(Account::copy);
    }

    @Override
    public void save(Account account) {
        accounts.put(account.id(), account.copy());
    }

    @Override
    public List<Account> all() {
        return accounts.values().stream().map(Account::copy).toList();
    }

    @Override
    public void reset() {
        accounts = new TreeMap<>();
    }

    @Override
    public Object snapshot() {
        return new TreeMap<>(accounts);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void restore(Object snapshot) {
        accounts = (Map<AccountId, Account>) snapshot;
    }
}
