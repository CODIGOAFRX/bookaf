package dev.pedrogomez.bookaf.adapter.in.rest;

import java.util.Objects;

/**
 * Información del sistema que expone {@code GET /api/system/info}. La crea bootstrap como bean.
 *
 * @param profile     perfil activo ({@code memory} o {@code postgres})
 * @param persistence adaptador de persistencia en uso (p. ej. {@code memoria}, {@code postgresql})
 * @param version     versión de la aplicación
 */
public record SystemInfo(String profile, String persistence, String version) {

    public SystemInfo {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(persistence, "persistence");
        Objects.requireNonNull(version, "version");
    }
}
