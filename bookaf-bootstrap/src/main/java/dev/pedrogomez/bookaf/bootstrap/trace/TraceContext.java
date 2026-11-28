package dev.pedrogomez.bookaf.bootstrap.trace;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Traza en curso del hilo (ADR 0004). El sequencer de un único escritor ejecuta cada comando de principio a fin en un
 * solo hilo, así que un {@code ThreadLocal} basta para propagarla.
 */
public final class TraceContext {

    /** Quién abrió la traza. Las de {@code SIM} (simulador y housekeeping) se muestrean. */
    public enum Origin { REST, WS, CLI, SIM }

    /** Estado mutable de una traza; solo lo toca su hilo. */
    public static final class Trace {
        final String traceId;
        final Origin origin;
        final boolean sampled;
        final long startNanos = System.nanoTime();
        int stepCounter;
        int emittedSteps;
        int portInDepth;
        long rootPortInNanos;
        long outPortsNanos;
        /** Tiempo de puertos out anidados dentro del puerto out en curso (pila), para sumar solo tiempo propio. */
        final java.util.ArrayDeque<long[]> outChildren = new java.util.ArrayDeque<>();
        String rootPort;
        String rootMethod;
        String drivingAdapter;

        Trace(String traceId, Origin origin, boolean sampled) {
            this.traceId = traceId;
            this.origin = origin;
            this.sampled = sampled;
        }

        public String traceId() {
            return traceId;
        }

        public Origin origin() {
            return origin;
        }

        /** Nombre del adaptador de entrada (p. ej. la clase del controlador que atiende la petición). */
        public void drivingAdapter(String name) {
            this.drivingAdapter = name;
        }
    }

    private static final ThreadLocal<Trace> CURRENT = new ThreadLocal<>();

    private TraceContext() {
    }

    public static Trace current() {
        return CURRENT.get();
    }

    static Trace open(String traceId, Origin origin, boolean sampled) {
        Trace trace = new Trace(traceId, origin, sampled);
        if (origin != Origin.SIM) {
            trace.stepCounter = 1; // el paso 1 es siempre el del adaptador de entrada
        }
        CURRENT.set(trace);
        return trace;
    }

    static void close() {
        CURRENT.remove();
    }

    /** Milisegundos con 3 decimales (sin coma flotante). */
    static BigDecimal millis(long nanos) {
        return BigDecimal.valueOf(nanos).movePointLeft(6).setScale(3, RoundingMode.HALF_UP);
    }
}
