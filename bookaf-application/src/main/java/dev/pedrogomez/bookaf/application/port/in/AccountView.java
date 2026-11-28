package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public record AccountView(AccountId id, String displayName, Money cash, Money availableCash, Money openExposure,
                          Money maxExposure, Map<Ticker, Long> positions, Map<Ticker, Long> availableShares,
                          int openReservations, boolean marketMaker) {

    public AccountView {
        positions = Collections.unmodifiableMap(new TreeMap<>(positions));
        availableShares = Collections.unmodifiableMap(new TreeMap<>(availableShares));
    }

    public static AccountView from(Account account) {
        Map<Ticker, Long> available = new TreeMap<>();
        account.positions().keySet().forEach(t -> available.put(t, account.availableShares(t)));
        return new AccountView(account.id(), account.displayName(), account.cash(), account.availableCash(),
                account.openExposure(), account.risk().maxExposure(), account.positions(), available,
                account.reservations().size(), account.risk().marketMaker());
    }
}
