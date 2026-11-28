package dev.pedrogomez.bookaf.domain.ledger;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Regla de cuadre: al menos dos apuntes y Σ DEBIT = Σ CREDIT por activo. */
final class Balancing {

    private Balancing() {
    }

    /** {@code true} si hay al menos dos apuntes y cada activo cuadra. */
    static boolean isBalanced(List<Posting> postings) {
        try {
            requireBalanced(postings);
            return true;
        } catch (UnbalancedEntryException e) {
            return false;
        }
    }

    static void requireBalanced(List<Posting> postings) {
        if (postings.size() < 2) {
            throw new UnbalancedEntryException("Un asiento necesita al menos dos apuntes");
        }
        Map<String, BigDecimal> net = new TreeMap<>();
        for (Posting p : postings) {
            net.merge(p.asset(), p.signedAmount(), BigDecimal::add);
        }
        net.forEach((asset, balance) -> {
            if (balance.signum() != 0) {
                throw new UnbalancedEntryException("El asiento no cuadra en " + asset + ": descuadre de " + balance.toPlainString());
            }
        });
    }
}
