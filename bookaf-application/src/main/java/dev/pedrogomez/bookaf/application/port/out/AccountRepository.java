package dev.pedrogomez.bookaf.application.port.out;

import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.shared.AccountId;

import java.util.List;
import java.util.Optional;

public interface AccountRepository {

    Optional<Account> find(AccountId id);

    /** Alta o sustitución completa (saldo, posiciones y reservas). */
    void save(Account account);

    /** Todas las cuentas, ordenadas por id. */
    List<Account> all();

    void reset();
}
