package dev.pedrogomez.bookaf.adapter.in.rest;

import dev.pedrogomez.bookaf.adapter.in.rest.dto.AccountDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.BookDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.IntegrityDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.JournalEntryDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.TradeDto;
import dev.pedrogomez.bookaf.application.port.in.GetLedgerAuditUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Consultas de mercado y de contabilidad (solo lectura). */
@RestController
@RequestMapping("/api")
public class MarketController {

    private final GetOrderBookUseCase books;
    private final GetLedgerAuditUseCase audit;

    public MarketController(GetOrderBookUseCase books, GetLedgerAuditUseCase audit) {
        this.books = books;
        this.audit = audit;
    }

    @GetMapping("/tickers")
    public List<String> tickers() {
        return books.tickers().stream().map(Ticker::symbol).toList();
    }

    @GetMapping("/book/{ticker}")
    public BookDto book(@PathVariable String ticker, @RequestParam(defaultValue = "10") int depth) {
        return RestMapper.toDto(books.snapshot(RestMapper.ticker(ticker), depth));
    }

    /** Trades más recientes primero; sin {@code ticker}, los de todos los tickers mezclados por secuencia. */
    @GetMapping("/trades")
    public List<TradeDto> trades(@RequestParam(required = false) String ticker,
                                 @RequestParam(defaultValue = "50") int limit) {
        Stream<TradeView> trades = ticker == null || ticker.isBlank()
                ? books.tickers().stream().flatMap(t -> books.recentTrades(t, limit).stream())
                .sorted(Comparator.comparingLong(TradeView::sequence).reversed()).limit(Math.max(limit, 0))
                : books.recentTrades(RestMapper.ticker(ticker), limit).stream();
        return trades.map(RestMapper::toDto).toList();
    }

    @GetMapping("/accounts")
    public List<AccountDto> accounts() {
        return audit.accounts().stream().map(RestMapper::toDto).toList();
    }

    @GetMapping("/ledger/entries")
    public List<JournalEntryDto> entries(@RequestParam(defaultValue = "50") int limit) {
        return audit.recentEntries(limit).stream().map(RestMapper::toDto).toList();
    }

    @GetMapping("/ledger/integrity")
    public IntegrityDto integrity() {
        return RestMapper.toDto(audit.integrity());
    }
}
