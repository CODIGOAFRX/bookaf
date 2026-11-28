package dev.pedrogomez.bookaf.domain.ledger;

import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.TradeId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static dev.pedrogomez.bookaf.domain.Fixtures.ALICE;
import static dev.pedrogomez.bookaf.domain.Fixtures.BKAF;
import static dev.pedrogomez.bookaf.domain.Fixtures.BOB;
import static dev.pedrogomez.bookaf.domain.Fixtures.FEE_RATE;
import static dev.pedrogomez.bookaf.domain.Fixtures.HOUSE;
import static dev.pedrogomez.bookaf.domain.Fixtures.T0;
import static dev.pedrogomez.bookaf.domain.Fixtures.px;
import static dev.pedrogomez.bookaf.domain.Fixtures.q;
import static org.assertj.core.api.Assertions.assertThat;

class TradeSettlementTest {

    private static Trade trade(String price, long qty) {
        return new Trade(TradeId.of("T-1"), BKAF, px(price), q(qty), OrderId.of("O-1"), OrderId.of("O-2"),
                ALICE, BOB, Side.BUY, T0, 1);
    }

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void importesExactosDeLaFormaCanonica() {
        // 4 × 100,50 = 402,00 · comisión 0,201 → 0,20 por parte
        EntryDraft draft = TradeSettlement.entryFor(trade("100.50", 4), FEE_RATE, HOUSE);
        assertThat(draft.kind()).isEqualTo(EntryKind.TRADE);
        assertThat(draft.tradeId()).contains(TradeId.of("T-1"));
        assertThat(draft.postings()).containsExactly(
                Posting.credit(LedgerAccount.cash(ALICE), d("402.20")),
                Posting.debit(LedgerAccount.cash(BOB), d("401.80")),
                Posting.debit(LedgerAccount.fees(HOUSE), d("0.40")),
                Posting.debit(LedgerAccount.securities(ALICE, BKAF), d("4")),
                Posting.credit(LedgerAccount.securities(BOB, BKAF), d("4")));
    }

    @Test
    void comisionRedondeaFloorAFavorDelCliente() {
        assertThat(TradeSettlement.feeFor(Money.of("30.00"), FEE_RATE)).isEqualTo(Money.of("0.01")); // 0,015 → 0,01
        assertThat(TradeSettlement.feeFor(Money.of("50.00"), FEE_RATE)).isEqualTo(Money.of("0.02")); // 0,025 → 0,02
        assertThat(TradeSettlement.feeFor(Money.of("1111.00"), FEE_RATE)).isEqualTo(Money.of("0.55")); // 0,5555 → 0,55
        assertThat(TradeSettlement.feeFor(Money.of("1999.98"), FEE_RATE)).isEqualTo(Money.of("0.99")); // 0,99999
    }

    @Test
    void sinComisionSeOmiteElApunteDeFees() {
        // 1 × 10,00 → 0,005 → 0,00 (FLOOR)
        EntryDraft redondeoACero = TradeSettlement.entryFor(trade("10.00", 1), FEE_RATE, HOUSE);
        assertThat(redondeoACero.postings()).hasSize(4)
                .noneMatch(p -> p.account().kind() == LedgerAccountKind.FEES);
        EntryDraft tasaCero = TradeSettlement.entryFor(trade("100.00", 3), BigDecimal.ZERO, HOUSE);
        assertThat(tasaCero.postings()).hasSize(4);
        assertThat(tasaCero.postings().getFirst().amount()).isEqualTo(d("300.00"));
    }

    @Test
    void cuadraPorActivoYSePuedeContabilizar() {
        DoubleEntryLedger ledger = new DoubleEntryLedger(() -> T0);
        ledger.post(TradeSettlement.entryFor(trade("99.99", 7), FEE_RATE, HOUSE));
        assertThat(ledger.verify().ok()).isTrue();
        // 7 × 99,99 = 699,93 · 0,349965 → 0,34 por parte
        assertThat(ledger.balanceOf(LedgerAccount.fees(HOUSE))).isEqualByComparingTo("0.68");
    }
}
