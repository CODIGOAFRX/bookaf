package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.risk.RiskRejection;
import dev.pedrogomez.bookaf.domain.shared.DomainException;

/** Rechazo por riesgo pre-trade. El código es el nombre del motivo (p. ej. {@code FAT_FINGER}). */
public class OrderRejectedException extends DomainException {

    private final RiskRejection reason;
    private final String detail;
    private final OrderView order;

    public OrderRejectedException(RiskRejection reason, String detail, OrderView order) {
        super(reason.name(), detail);
        this.reason = reason;
        this.detail = detail;
        this.order = order;
    }

    public RiskRejection reason() {
        return reason;
    }

    public String detail() {
        return detail;
    }

    public OrderView order() {
        return order;
    }
}
