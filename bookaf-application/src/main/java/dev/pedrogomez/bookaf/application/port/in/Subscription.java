package dev.pedrogomez.bookaf.application.port.in;

/** Suscripción a eventos; {@link #close()} la da de baja y es idempotente. */
public interface Subscription extends AutoCloseable {

    boolean isActive();

    @Override
    void close();
}
