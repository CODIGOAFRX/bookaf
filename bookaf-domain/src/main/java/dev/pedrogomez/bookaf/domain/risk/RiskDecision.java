package dev.pedrogomez.bookaf.domain.risk;

import dev.pedrogomez.bookaf.domain.account.Reservation;

import java.util.Objects;

public sealed interface RiskDecision {

    record Approved(Reservation reservation) implements RiskDecision {
        public Approved {
            Objects.requireNonNull(reservation, "reservation");
        }
    }

    record Rejected(RiskRejection reason, String detail) implements RiskDecision {
        public Rejected {
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(detail, "detail");
        }
    }
}
