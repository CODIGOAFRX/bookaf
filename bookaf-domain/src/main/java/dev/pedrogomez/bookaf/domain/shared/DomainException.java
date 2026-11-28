package dev.pedrogomez.bookaf.domain.shared;

/** Excepción base del dominio. Cada subtipo lleva un código estable que los adaptadores traducen (p. ej. a ProblemDetail). */
public class DomainException extends RuntimeException {

    private final String code;

    public DomainException(String code, String message) {
        super(message);
        this.code = requireCode(code);
    }

    public DomainException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = requireCode(code);
    }

    private static String requireCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("El código de la excepción no puede estar vacío");
        }
        return code;
    }

    public String code() {
        return code;
    }
}
