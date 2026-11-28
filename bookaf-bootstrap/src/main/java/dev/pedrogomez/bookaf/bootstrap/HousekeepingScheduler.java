package dev.pedrogomez.bookaf.bootstrap;

import dev.pedrogomez.bookaf.application.port.in.MarketHousekeepingUseCase;
import org.springframework.context.SmartLifecycle;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Llama a {@link MarketHousekeepingUseCase#tick()} cada {@value #PERIOD_MS} ms (salvo en la CLI). */
public final class HousekeepingScheduler implements SmartLifecycle {

    static final long PERIOD_MS = 250;
    static final int PHASE = MarketSimulatorLifecycle.PHASE + 1;
    private static final System.Logger LOG = System.getLogger(HousekeepingScheduler.class.getName());

    private final MarketHousekeepingUseCase housekeeping;
    private final boolean enabled;
    private ScheduledExecutorService scheduler;
    private boolean running;

    public HousekeepingScheduler(MarketHousekeepingUseCase housekeeping, boolean enabled) {
        this.housekeeping = housekeeping;
        this.enabled = enabled;
    }

    @Override
    public synchronized void start() {
        running = true;
        if (!enabled || scheduler != null) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "bookaf-housekeeping");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(this::safeTick, PERIOD_MS, PERIOD_MS, TimeUnit.MILLISECONDS);
    }

    private void safeTick() {
        try {
            housekeeping.tick();
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "Fallo en el housekeeping del mercado", e);
        }
    }

    @Override
    public synchronized void stop() {
        running = false;
        if (scheduler != null) {
            scheduler.shutdownNow();
            try {
                scheduler.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            scheduler = null;
        }
    }

    @Override
    public synchronized boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return PHASE;
    }
}
