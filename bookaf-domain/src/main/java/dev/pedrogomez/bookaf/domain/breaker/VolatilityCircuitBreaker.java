package dev.pedrogomez.bookaf.domain.breaker;

import dev.pedrogomez.bookaf.domain.shared.Price;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Breaker de volatilidad por ticker. La referencia es el precio más antiguo de la ventana deslizante
 * (o el último precio si la ventana está vacía). Un trade fuera de la banda dispara un halt de
 * {@code cooldown}; al vencer, el mercado reanuda solo, con la ventana limpia.
 */
public final class VolatilityCircuitBreaker {

    private record Tick(Instant at, Price price) {
    }

    private final BreakerConfig config;
    private final Deque<Tick> window = new ArrayDeque<>();
    private final List<BreakerTransition> transitions = new ArrayList<>();
    private Price lastPrice;
    private Instant haltedUntil;

    public VolatilityCircuitBreaker(BreakerConfig config) {
        this(config, Optional.empty());
    }

    /** @param lastPrice referencia inicial (p. ej. el precio de apertura). */
    public VolatilityCircuitBreaker(BreakerConfig config, Optional<Price> lastPrice) {
        this.config = Objects.requireNonNull(config, "config");
        this.lastPrice = Objects.requireNonNull(lastPrice, "lastPrice").orElse(null);
    }

    public VolatilityCircuitBreaker copy() {
        VolatilityCircuitBreaker copy = new VolatilityCircuitBreaker(config, Optional.ofNullable(lastPrice));
        copy.window.addAll(window);
        copy.transitions.addAll(transitions);
        copy.haltedUntil = haltedUntil;
        return copy;
    }

    /** Banda vigente en {@code now}: [ref·(1−t), ref·(1+t)] redondeada hacia dentro al tick. */
    public PriceBand band(Instant now) {
        Optional<Price> reference = referencePrice(now);
        if (reference.isEmpty()) {
            return PriceBand.open();
        }
        BigDecimal ref = reference.get().value();
        BigDecimal lower = ref.multiply(BigDecimal.ONE.subtract(config.threshold()));
        BigDecimal upper = ref.multiply(BigDecimal.ONE.add(config.threshold()));
        return PriceBand.of(Price.ofRounded(lower, RoundingMode.CEILING), Price.ofRounded(upper, RoundingMode.FLOOR));
    }

    public Optional<Price> referencePrice(Instant now) {
        prune(now);
        if (!window.isEmpty()) {
            return Optional.of(window.peekFirst().price());
        }
        return Optional.ofNullable(lastPrice);
    }

    /**
     * Registra un trade. Si la ventana estaba vacía, antes se ancla el último precio conocido en {@code now}:
     * así la referencia no «se arrastra» con el primer trade de una ventana nueva.
     */
    public void recordTrade(Price price, Instant now) {
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(now, "now");
        prune(now);
        if (window.isEmpty() && lastPrice != null) {
            window.addLast(new Tick(now, lastPrice));
        }
        window.addLast(new Tick(now, price));
        lastPrice = price;
    }

    /** Detiene el mercado durante {@code cooldown}. Si ya está detenido no hace nada. */
    public void trip(Instant now) {
        trip(now, Optional.empty());
    }

    public void trip(Instant now, Price triggerPrice) {
        trip(now, Optional.of(triggerPrice));
    }

    private void trip(Instant now, Optional<Price> triggerPrice) {
        Objects.requireNonNull(now, "now");
        if (status(now) == MarketStatus.HALTED) {
            return;
        }
        Optional<Price> reference = referencePrice(now);
        haltedUntil = now.plus(config.cooldown());
        transitions.add(new BreakerTransition(MarketStatus.HALTED, now, Optional.of(haltedUntil), reference, triggerPrice));
    }

    /** Estado en {@code now}. Si el enfriamiento ha vencido, reanuda: limpia la ventana y la referencia pasa a ser el último precio. */
    public MarketStatus status(Instant now) {
        Objects.requireNonNull(now, "now");
        if (haltedUntil == null) {
            return MarketStatus.OPEN;
        }
        if (now.isBefore(haltedUntil)) {
            return MarketStatus.HALTED;
        }
        Instant resumedAt = haltedUntil;
        haltedUntil = null;
        window.clear();
        transitions.add(new BreakerTransition(MarketStatus.OPEN, resumedAt, Optional.empty(),
                Optional.ofNullable(lastPrice), Optional.empty()));
        return MarketStatus.OPEN;
    }

    public Optional<Instant> haltedUntil() {
        return Optional.ofNullable(haltedUntil);
    }

    public Optional<Price> lastPrice() {
        return Optional.ofNullable(lastPrice);
    }

    public BreakerConfig config() {
        return config;
    }

    /** Devuelve y vacía las transiciones pendientes, en orden. */
    public List<BreakerTransition> drainTransitions() {
        List<BreakerTransition> drained = List.copyOf(transitions);
        transitions.clear();
        return drained;
    }

    private void prune(Instant now) {
        Instant horizon = now.minus(config.window());
        while (!window.isEmpty() && window.peekFirst().at().isBefore(horizon)) {
            window.removeFirst();
        }
    }
}
