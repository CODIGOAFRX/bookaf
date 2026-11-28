package dev.pedrogomez.bookaf.adapter.in.rest;

import dev.pedrogomez.bookaf.adapter.in.rest.dto.BurstRequest;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.ChaosOutcomeDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.FlashCrashRequest;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.MarketMakersDto;
import dev.pedrogomez.bookaf.application.port.in.ManageChaosUseCase;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Acciones de caos y reset de la demo. */
@RestController
@RequestMapping("/api")
public class ChaosController {

    private final ManageChaosUseCase chaos;

    public ChaosController(ManageChaosUseCase chaos) {
        this.chaos = chaos;
    }

    @PostMapping("/chaos/flash-crash")
    public ChaosOutcomeDto flashCrash(@Valid @RequestBody FlashCrashRequest request) {
        return RestMapper.toDto(chaos.flashCrash(RestMapper.ticker(request.ticker()), request.percent()));
    }

    @PostMapping("/chaos/burst")
    public ChaosOutcomeDto burst(@Valid @RequestBody BurstRequest request) {
        return RestMapper.toDto(chaos.burst(RestMapper.ticker(request.ticker()), request.count()));
    }

    @PostMapping("/chaos/market-makers")
    public MarketMakersDto setMarketMakers(@Valid @RequestBody MarketMakersDto request) {
        chaos.setMarketMakers(request.enabled());
        return new MarketMakersDto(chaos.marketMakersEnabled());
    }

    @GetMapping("/chaos/market-makers")
    public MarketMakersDto marketMakers() {
        return new MarketMakersDto(chaos.marketMakersEnabled());
    }

    @PostMapping("/demo/reset")
    public ResponseEntity<Void> reset() {
        chaos.resetDemo();
        return ResponseEntity.noContent().build();
    }
}
