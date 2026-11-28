package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.domain.shared.Price;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Huella de idempotencia: SHA-256 de los campos canónicos de la orden (sin la clave). */
public final class Fingerprints {

    private Fingerprints() {
    }

    public static String of(SubmitOrderCommand command) {
        String canonical = String.join("|",
                command.accountId().value(),
                command.ticker().symbol(),
                command.side().name(),
                command.type().name(),
                command.tif().name(),
                Long.toString(command.quantity().units()),
                command.limitPrice().map(Price::toString).orElse(""));
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible en la JVM", e);
        }
    }
}
