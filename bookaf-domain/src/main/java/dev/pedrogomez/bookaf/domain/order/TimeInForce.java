package dev.pedrogomez.bookaf.domain.order;

public enum TimeInForce {
    /** Válida hasta cancelar: el resto descansa en el libro. */
    GTC,
    /** Inmediata o cancelar: casa lo que pueda y cancela el resto. */
    IOC,
    /** Todo o nada: casa entera al instante o se cancela sin trades. */
    FOK
}
