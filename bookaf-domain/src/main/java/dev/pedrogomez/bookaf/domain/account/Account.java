package dev.pedrogomez.bookaf.domain.account;

import dev.pedrogomez.bookaf.domain.ledger.LedgerAccountKind;
import dev.pedrogomez.bookaf.domain.ledger.Posting;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Proyección de saldos de un titular. El efectivo y las posiciones solo cambian aplicando postings
 * del ledger ({@link #apply}); las reservas bloquean recursos de órdenes vivas.
 *
 * <p>Ajuste tras una ejecución: {@link #adjustReservationAfterFill(Reservation)} sustituye la reserva
 * de la orden por la recalculada sobre su cantidad pendiente (equivale a {@code release} + {@code reserve}).
 */
public final class Account {

    private final AccountId id;
    private final String displayName;
    private final RiskProfile risk;
    private Money cash;
    private final Map<Ticker, Long> positions = new TreeMap<>();
    private final Map<OrderId, Reservation> reservations = new LinkedHashMap<>();

    public Account(AccountId id, String displayName, RiskProfile risk) {
        this.id = Objects.requireNonNull(id, "id");
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.risk = Objects.requireNonNull(risk, "risk");
        this.cash = Money.ZERO;
    }

    /** Reconstruye una cuenta con su estado completo (persistencia). */
    public static Account rehydrate(AccountId id, String displayName, RiskProfile risk, Money cash,
                                    Map<Ticker, Long> positions, List<Reservation> reservations) {
        Account account = new Account(id, displayName, risk);
        account.cash = Objects.requireNonNull(cash, "cash");
        positions.forEach((ticker, shares) -> {
            if (shares != 0) {
                account.positions.put(ticker, shares);
            }
        });
        reservations.forEach(account::reserve);
        return account;
    }

    public Account copy() {
        return rehydrate(id, displayName, risk, cash, positions, List.copyOf(reservations.values()));
    }

    /** Aplica un posting del ledger. Ignora los de otros titulares y los de EQUITY (contrapartida de siembra). */
    public void apply(Posting posting) {
        Objects.requireNonNull(posting, "posting");
        if (!posting.account().owner().equals(id)) {
            return;
        }
        LedgerAccountKind kind = posting.account().kind();
        switch (kind) {
            case CASH, FEES -> cash = cash.plus(Money.of(posting.signedAmount()));
            case SECURITIES -> {
                Ticker ticker = Ticker.of(posting.asset());
                long delta = posting.signedAmount().longValueExact();
                long updated = Math.addExact(positions.getOrDefault(ticker, 0L), delta);
                if (updated == 0) {
                    positions.remove(ticker);
                } else {
                    positions.put(ticker, updated);
                }
            }
            case EQUITY -> {
                // La equity de siembra no forma parte de la proyección de saldos.
            }
        }
    }

    public void reserve(Reservation reservation) {
        Objects.requireNonNull(reservation, "reservation");
        if (reservations.containsKey(reservation.orderId())) {
            throw new IllegalStateException("La orden " + reservation.orderId() + " ya tiene reserva en " + id);
        }
        reservations.put(reservation.orderId(), reservation);
    }

    public Optional<Reservation> release(OrderId orderId) {
        return Optional.ofNullable(reservations.remove(orderId));
    }

    /** Sustituye la reserva de {@code remainder.orderId()} por la del resto pendiente; si queda vacía, la libera. */
    public void adjustReservationAfterFill(Reservation remainder) {
        Objects.requireNonNull(remainder, "remainder");
        if (!reservations.containsKey(remainder.orderId())) {
            throw new IllegalStateException("La orden " + remainder.orderId() + " no tiene reserva en " + id);
        }
        if (remainder.isEmpty()) {
            reservations.remove(remainder.orderId());
        } else {
            reservations.put(remainder.orderId(), remainder);
        }
    }

    public Money availableCash() {
        Money reserved = Money.ZERO;
        for (Reservation r : reservations.values()) {
            reserved = reserved.plus(r.cash());
        }
        return cash.minus(reserved);
    }

    public long availableShares(Ticker ticker) {
        long reserved = 0;
        for (Reservation r : reservations.values()) {
            if (r.ticker().equals(ticker)) {
                reserved = Math.addExact(reserved, r.shares());
            }
        }
        return position(ticker) - reserved;
    }

    public Money openExposure() {
        Money exposure = Money.ZERO;
        for (Reservation r : reservations.values()) {
            exposure = exposure.plus(r.exposure());
        }
        return exposure;
    }

    public long position(Ticker ticker) {
        return positions.getOrDefault(ticker, 0L);
    }

    public Optional<Reservation> reservation(OrderId orderId) {
        return Optional.ofNullable(reservations.get(orderId));
    }

    public AccountId id() { return id; }
    public String displayName() { return displayName; }
    public RiskProfile risk() { return risk; }
    public Money cash() { return cash; }
    public Map<Ticker, Long> positions() { return Collections.unmodifiableMap(positions); }
    public Map<OrderId, Reservation> reservations() { return Collections.unmodifiableMap(reservations); }

    @Override
    public String toString() {
        return "Account[" + id + " cash=" + cash + " positions=" + positions + " reservations=" + reservations.size() + "]";
    }
}
