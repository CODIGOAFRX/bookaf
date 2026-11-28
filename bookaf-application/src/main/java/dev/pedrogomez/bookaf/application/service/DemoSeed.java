package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.account.RiskProfile;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;
import dev.pedrogomez.bookaf.domain.ledger.SeedDeposits;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Datos semilla de la demo (§4). Todo saldo inicial entra por asientos de depósito. */
public final class DemoSeed {

    public static final Ticker BKAF = Ticker.of("BKAF");
    public static final Ticker NOVA = Ticker.of("NOVA");
    public static final Ticker ORBX = Ticker.of("ORBX");

    public static final AccountId USER = AccountId.of("DEMO-1");
    public static final AccountId DEMO_2 = AccountId.of("DEMO-2");
    public static final AccountId DEMO_3 = AccountId.of("DEMO-3");
    public static final AccountId MM_1 = AccountId.of("MM-1");
    public static final AccountId MM_2 = AccountId.of("MM-2");
    public static final AccountId CHAOS = AccountId.of("CHAOS-1");
    public static final AccountId HOUSE = AccountId.of("HOUSE");
    public static final AccountId SYSTEM = AccountId.of("SYSTEM");

    /** Cuenta de demo con su depósito inicial. */
    public record SeedAccount(AccountId id, String displayName, RiskProfile risk, Money cash, long sharesPerTicker) {
        public SeedAccount {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(displayName, "displayName");
            Objects.requireNonNull(risk, "risk");
            Objects.requireNonNull(cash, "cash");
        }
    }

    private static final Optional<BigDecimal> FAT_FINGER_5 = Optional.of(new BigDecimal("0.05"));

    private final Map<Ticker, Price> openingPrices;
    private final List<SeedAccount> accounts;

    public DemoSeed() {
        Map<Ticker, Price> prices = new LinkedHashMap<>();
        prices.put(BKAF, Price.of("100.00"));
        prices.put(NOVA, Price.of("42.50"));
        prices.put(ORBX, Price.of("250.00"));
        this.openingPrices = Collections.unmodifiableMap(prices);

        RiskProfile demo = new RiskProfile(Money.of("250000.00"), FAT_FINGER_5, false);
        RiskProfile marketMaker = new RiskProfile(Money.of("50000000.00"), Optional.empty(), true);
        // El contrato no fija la exposición de CHAOS-1: se le da margen de sobra para barrer cualquier libro.
        RiskProfile chaos = new RiskProfile(Money.of("1000000000.00"), Optional.empty(), false);
        this.accounts = List.of(
                new SeedAccount(USER, "Tu cuenta", demo, Money.of("100000.00"), 500),
                new SeedAccount(DEMO_2, "Demo 2", demo, Money.of("100000.00"), 500),
                new SeedAccount(DEMO_3, "Demo 3", demo, Money.of("100000.00"), 500),
                new SeedAccount(MM_1, "Creador de mercado 1", marketMaker, Money.of("10000000.00"), 100_000),
                new SeedAccount(MM_2, "Creador de mercado 2", marketMaker, Money.of("10000000.00"), 100_000),
                new SeedAccount(CHAOS, "Caos", chaos, Money.of("50000000.00"), 1_000_000),
                new SeedAccount(HOUSE, "Casa (comisiones)", RiskProfile.none(), Money.ZERO, 0),
                new SeedAccount(SYSTEM, "Sistema (equity de siembra)", RiskProfile.none(), Money.ZERO, 0));
    }

    /** Tickers y precio de apertura, en orden de presentación. */
    public Map<Ticker, Price> openingPrices() {
        return openingPrices;
    }

    public List<SeedAccount> accounts() {
        return accounts;
    }

    /**
     * Crea las cuentas y contabiliza sus depósitos (un asiento por cuenta con saldo). Debe ejecutarse dentro
     * de una transacción y con el ledger y las cuentas vacíos.
     *
     * @return los asientos contabilizados, en orden
     */
    public List<JournalEntry> seed(AccountRepository accountRepository, LedgerRepository ledger) {
        List<JournalEntry> entries = new ArrayList<>();
        for (SeedAccount seed : accounts) {
            Account account = new Account(seed.id(), seed.displayName(), seed.risk());
            Map<Ticker, Long> shares = new LinkedHashMap<>();
            if (seed.sharesPerTicker() > 0) {
                openingPrices.keySet().forEach(ticker -> shares.put(ticker, seed.sharesPerTicker()));
            }
            SeedDeposits.depositFor(seed.id(), seed.cash(), shares, SYSTEM).ifPresent(draft -> {
                JournalEntry entry = ledger.append(draft);
                entry.postings().forEach(account::apply);
                entries.add(entry);
            });
            accountRepository.save(account);
        }
        return entries;
    }
}
