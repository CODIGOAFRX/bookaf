package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.DomainException;

public class AccountNotFoundException extends DomainException {

    public static final String CODE = "ACCOUNT_NOT_FOUND";

    public AccountNotFoundException(AccountId accountId) {
        super(CODE, "No existe la cuenta " + accountId);
    }
}
