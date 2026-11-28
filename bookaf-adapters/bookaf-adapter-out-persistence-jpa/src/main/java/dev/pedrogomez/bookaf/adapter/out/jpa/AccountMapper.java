package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.AccountEntity;
import dev.pedrogomez.bookaf.adapter.out.jpa.entity.ReservationEmbeddable;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.account.Reservation;
import dev.pedrogomez.bookaf.domain.account.RiskProfile;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** Traducción entre {@link Account} (dominio) y {@link AccountEntity} (JPA). */
final class AccountMapper {

    private AccountMapper() {
    }

    /** Vuelca el estado completo de la cuenta en la entidad gestionada, modificando sus colecciones en sitio. */
    static void copyInto(AccountEntity entity, Account account) {
        RiskProfile risk = account.risk();
        entity.update(account.displayName(), account.cash().amount(), risk.maxExposure().amount(),
                risk.fatFingerThreshold().orElse(null), risk.marketMaker());

        Map<String, Long> positions = new HashMap<>();
        account.positions().forEach((ticker, shares) -> positions.put(ticker.symbol(), shares));
        syncInPlace(entity.getPositions(), positions);

        Map<String, ReservationEmbeddable> reservations = new HashMap<>();
        account.reservations().forEach((orderId, r) -> reservations.put(orderId.value(),
                new ReservationEmbeddable(r.cash().amount(), r.ticker().symbol(), r.shares(), r.exposure().amount())));
        syncInPlace(entity.getReservations(), reservations);
    }

    static Account toDomain(AccountEntity e) {
        RiskProfile risk = new RiskProfile(Money.of(e.getMaxExposure()),
                Optional.ofNullable(e.getFatFingerThreshold()).map(t -> t.stripTrailingZeros()), e.isMarketMaker());
        Map<Ticker, Long> positions = new TreeMap<>();
        e.getPositions().forEach((ticker, shares) -> positions.put(Ticker.of(ticker), shares));
        List<Reservation> reservations = new ArrayList<>();
        new TreeMap<>(e.getReservations()).forEach((orderId, r) -> reservations.add(new Reservation(
                OrderId.of(orderId), Money.of(r.getCash()), Ticker.of(r.getTicker()), r.getShares(),
                Money.of(r.getExposure()))));
        return Account.rehydrate(AccountId.of(e.getId()), e.getDisplayName(), risk, Money.of(e.getCash()), positions,
                reservations);
    }

    /** Quita las claves que sobran y pone o sustituye las demás, sin cambiar la referencia de la colección. */
    private static <V> void syncInPlace(Map<String, V> target, Map<String, V> desired) {
        target.keySet().retainAll(desired.keySet());
        desired.forEach((key, value) -> {
            if (!value.equals(target.get(key))) {
                target.put(key, value);
            }
        });
    }
}
