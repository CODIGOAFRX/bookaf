package dev.pedrogomez.bookaf.bootstrap;

import dev.pedrogomez.bookaf.adapter.out.marketsim.MarketMakerSimulator;
import org.springframework.context.SmartLifecycle;

/** Arranca los ticks del simulador tras la siembra (salvo en la CLI) y lo cierra al parar el contexto. */
public final class MarketSimulatorLifecycle implements SmartLifecycle {

    static final int PHASE = DemoInitializer.PHASE + 1;

    private final MarketMakerSimulator simulator;
    private final boolean autoStart;
    private volatile boolean running;

    public MarketSimulatorLifecycle(MarketMakerSimulator simulator, boolean autoStart) {
        this.simulator = simulator;
        this.autoStart = autoStart;
    }

    public MarketMakerSimulator simulator() {
        return simulator;
    }

    @Override
    public void start() {
        if (autoStart) {
            simulator.start();
        }
        running = true;
    }

    @Override
    public void stop() {
        simulator.close();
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
