package dev.pedrogomez.bookaf.bootstrap;

import dev.pedrogomez.bookaf.application.port.in.GetLedgerAuditUseCase;
import dev.pedrogomez.bookaf.application.port.in.ManageChaosUseCase;
import org.springframework.context.SmartLifecycle;

/**
 * Siembra la demo al arrancar, antes que el simulador y el servidor web: en memoria siempre; en PostgreSQL solo si la
 * base está vacía (sin cuentas), para no borrar una sesión anterior.
 */
public final class DemoInitializer implements SmartLifecycle {

    static final int PHASE = 0;

    private final ManageChaosUseCase chaos;
    private final GetLedgerAuditUseCase audit;
    private final boolean persistent;
    private volatile boolean running;

    public DemoInitializer(ManageChaosUseCase chaos, GetLedgerAuditUseCase audit, boolean persistent) {
        this.chaos = chaos;
        this.audit = audit;
        this.persistent = persistent;
    }

    @Override
    public void start() {
        if (!persistent || audit.accounts().isEmpty()) {
            chaos.resetDemo();
        }
        running = true;
    }

    @Override
    public void stop() {
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return PHASE;
    }
}
