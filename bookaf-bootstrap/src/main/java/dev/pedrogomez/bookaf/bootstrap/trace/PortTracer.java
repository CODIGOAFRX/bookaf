package dev.pedrogomez.bookaf.bootstrap.trace;

import dev.pedrogomez.bookaf.adapter.in.ws.MarketWebSocketHandler;
import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.RelayEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.StreamEventsUseCase;
import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.SequencePort;
import dev.pedrogomez.bookaf.bootstrap.trace.TraceContext.Origin;
import dev.pedrogomez.bookaf.bootstrap.trace.TraceContext.Trace;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Envoltorio de puertos con proxies JDK (ADR 0004). Cada llamada a un puerto {@code in} u {@code out} emite
 * {@code port.touched}; al cerrar la traza se emite {@code trace.completed}. Todo va directo a
 * {@link RelayEventsUseCase#relay} (telemetría efímera, fuera de la transacción y del outbox).
 *
 * <p>No se trazan {@link StreamEventsUseCase}, {@link RelayEventsUseCase}, {@link ClockPort} ni {@link SequencePort}.
 * Las trazas abiertas sin petición de usuario (simulador, housekeeping) son de origen {@code SIM} y se emiten 1 de cada
 * {@value #SIM_SAMPLE_RATE}.
 */
public final class PortTracer {

    public static final String PORT_IN_PACKAGE = "dev.pedrogomez.bookaf.application.port.in";
    public static final String PORT_OUT_PACKAGE = "dev.pedrogomez.bookaf.application.port.out";
    public static final int SIM_SAMPLE_RATE = 20;
    static final Set<Class<?>> UNTRACED = Set.of(StreamEventsUseCase.class, RelayEventsUseCase.class, ClockPort.class,
            SequencePort.class);

    public enum Layer { DRIVING_ADAPTER, PORT_IN, PORT_OUT }

    /**
     * Puertos «de ámbito»: envuelven la lógica de dominio (el {@code Supplier} de la transacción corre dentro), así que
     * su tiempo no se suma a {@code outPortsMs}; sí se suma el de los puertos que se llaman dentro.
     */
    static final Set<String> SCOPE_PORTS = Set.of("TransactionRunner");

    private final Supplier<RelayEventsUseCase> relay;
    private final BooleanSupplier cliThread;
    private final AtomicLong simTraces = new AtomicLong();

    /**
     * @param relay     destino de la telemetría (se resuelve tarde para no crear el hub antes de tiempo)
     * @param cliThread {@code true} si el hilo actual es el de la CLI (perfil {@code cli})
     */
    public PortTracer(Supplier<RelayEventsUseCase> relay, BooleanSupplier cliThread) {
        this.relay = relay;
        this.cliThread = cliThread;
    }

    // ------------------------------------------------------------------ proxies

    /** Interfaces de puerto trazables que implementa {@code type}. */
    public static List<Class<?>> tracedPortInterfaces(Class<?> type) {
        Set<Class<?>> found = new LinkedHashSet<>();
        collect(type, found);
        return found.stream().filter(i -> layerOf(i) != null && !UNTRACED.contains(i)).toList();
    }

    private static void collect(Class<?> type, Set<Class<?>> out) {
        if (type == null) {
            return;
        }
        for (Class<?> i : type.getInterfaces()) {
            out.add(i);
            collect(i, out);
        }
        collect(type.getSuperclass(), out);
    }

    static Layer layerOf(Class<?> iface) {
        String pkg = iface.getPackageName();
        if (pkg.equals(PORT_IN_PACKAGE)) {
            return Layer.PORT_IN;
        }
        if (pkg.equals(PORT_OUT_PACKAGE)) {
            return Layer.PORT_OUT;
        }
        return null;
    }

    /** Proxy que expone solo {@code iface}: así cada interfaz tiene un único bean candidato. */
    public <T> T wrap(Class<T> iface, T target) {
        return iface.cast(wrap(target, List.of(iface)));
    }

    public Object wrap(Object target, List<Class<?>> interfaces) {
        if (isTraced(target) || interfaces.isEmpty()) {
            return target;
        }
        return Proxy.newProxyInstance(target.getClass().getClassLoader(), interfaces.toArray(Class<?>[]::new),
                new Handler(target));
    }

    public static boolean isTraced(Object bean) {
        return bean != null && Proxy.isProxyClass(bean.getClass())
                && Proxy.getInvocationHandler(bean) instanceof Handler;
    }

    /** Implementación real que hay detrás de un proxy (o el propio objeto). */
    public static Object unwrap(Object bean) {
        return isTraced(bean) ? ((Handler) Proxy.getInvocationHandler(bean)).target : bean;
    }

    private final class Handler implements InvocationHandler {

        private final Object target;
        private final String adapter;

        private Handler(Object target) {
            this.target = target;
            this.adapter = target.getClass().getSimpleName();
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "Trazado(" + target + ")";
                    default -> invokeTarget(method, args);
                };
            }
            Layer layer = layerOf(method.getDeclaringClass());
            if (layer == null) {
                return invokeTarget(method, args);
            }
            return traced(layer, method.getDeclaringClass().getSimpleName(), method.getName(), adapter,
                    () -> invokeTarget(method, args));
        }

        private Object invokeTarget(Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }

    @FunctionalInterface
    interface Call {
        Object run() throws Throwable;
    }

    // ------------------------------------------------------------------ trazas

    private Object traced(Layer layer, String port, String method, String adapter, Call call) throws Throwable {
        Trace trace = TraceContext.current();
        boolean opened = false;
        if (trace == null) {
            if (layer == Layer.PORT_OUT) {
                return call.run(); // un puerto out sin caso de uso detrás (p. ej. arranque): no es una traza
            }
            trace = openImplicit();
            opened = true;
        }
        int step = ++trace.stepCounter;
        long start = System.nanoTime();
        if (layer == Layer.PORT_IN) {
            if (trace.portInDepth == 0 && trace.rootPort == null) {
                trace.rootPort = port;
                trace.rootMethod = method;
            }
            trace.portInDepth++;
        }
        trace.outChildren.push(new long[1]);
        String outcome = "OK";
        try {
            return call.run();
        } catch (Throwable e) {
            outcome = "ERROR";
            throw e;
        } finally {
            long duration = System.nanoTime() - start;
            // Tiempo propio: la duración menos la de los puertos anidados dentro de esta llamada.
            long nested = trace.outChildren.pop()[0];
            if (!trace.outChildren.isEmpty()) {
                trace.outChildren.peek()[0] += duration;
            }
            if (layer == Layer.PORT_IN) {
                trace.portInDepth--;
                if (trace.portInDepth == 0) {
                    trace.rootPortInNanos += duration;
                }
            } else if (!SCOPE_PORTS.contains(port)) {
                trace.outPortsNanos += Math.max(0, duration - nested);
            }
            touched(trace, step, layer, port, method, adapter, start, duration, outcome);
            if (opened) {
                if (trace.origin != Origin.SIM) {
                    touched(trace, 1, Layer.DRIVING_ADAPTER, drivingPort(trace.origin), method,
                            trace.drivingAdapter != null ? trace.drivingAdapter : drivingAdapterName(trace.origin),
                            trace.startNanos, System.nanoTime() - trace.startNanos, outcome);
                }
                complete(trace);
            }
        }
    }

    private Trace openImplicit() {
        Optional<String> wsMessage = MarketWebSocketHandler.currentMessageId();
        if (wsMessage.isPresent()) {
            return TraceContext.open(wsMessage.get(), Origin.WS, true);
        }
        if (cliThread.getAsBoolean()) {
            return TraceContext.open(UUID.randomUUID().toString(), Origin.CLI, true);
        }
        boolean sampled = simTraces.getAndIncrement() % SIM_SAMPLE_RATE == 0;
        return TraceContext.open(UUID.randomUUID().toString(), Origin.SIM, sampled);
    }

    private static String drivingPort(Origin origin) {
        return switch (origin) {
            case REST -> "REST";
            case WS -> "WebSocket";
            case CLI -> "CLI";
            case SIM -> "SIM";
        };
    }

    private static String drivingAdapterName(Origin origin) {
        return switch (origin) {
            case REST -> "RestController";
            case WS -> "MarketWebSocketHandler";
            case CLI -> "CliRunner";
            case SIM -> "MarketMakerSimulator";
        };
    }

    // ------------------------------------------------------------------ API para el filtro REST

    /** Abre la traza de una petición HTTP con su {@code X-Request-Id}. */
    public Trace openRest(String requestId) {
        return TraceContext.open(requestId, Origin.REST, true);
    }

    /**
     * Cierra la traza HTTP: emite el paso {@code DRIVING_ADAPTER} ({@code REST}, {@code "POST /api/orders"}) y
     * {@code trace.completed}, solo si la petición tocó algún puerto.
     */
    public void closeRest(Trace trace, String httpMethodAndPath, boolean failed) {
        try {
            if (trace.stepCounter > 1) {
                touched(trace, 1, Layer.DRIVING_ADAPTER, "REST", httpMethodAndPath,
                        trace.drivingAdapter != null ? trace.drivingAdapter : "RestController", trace.startNanos,
                        System.nanoTime() - trace.startNanos, failed ? "ERROR" : "OK");
                complete(trace);
            }
        } finally {
            TraceContext.close();
        }
    }

    // ------------------------------------------------------------------ emisión

    private void touched(Trace trace, int step, Layer layer, String port, String method, String adapter, long start,
                         long duration, String outcome) {
        if (!trace.sampled) {
            return;
        }
        trace.emittedSteps++;
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("traceId", trace.traceId);
        p.put("origin", trace.origin.name());
        p.put("step", step);
        p.put("layer", layer.name());
        p.put("port", port);
        p.put("method", method);
        p.put("adapter", adapter);
        p.put("startedAtMs", TraceContext.millis(start - trace.startNanos));
        p.put("durationMs", TraceContext.millis(duration));
        p.put("outcome", outcome);
        emit(EventEnvelope.PORT_TOUCHED, p);
    }

    private void complete(Trace trace) {
        try {
            if (!trace.sampled) {
                return;
            }
            long total = trace.rootPortInNanos;
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("traceId", trace.traceId);
            p.put("origin", trace.origin.name());
            p.put("rootPort", trace.rootPort == null ? "" : trace.rootPort);
            p.put("rootMethod", trace.rootMethod == null ? "" : trace.rootMethod);
            p.put("totalMs", TraceContext.millis(total));
            p.put("outPortsMs", TraceContext.millis(trace.outPortsNanos));
            p.put("domainMs", TraceContext.millis(Math.max(0, total - trace.outPortsNanos)));
            p.put("adapterMs", TraceContext.millis(System.nanoTime() - trace.startNanos));
            p.put("steps", trace.emittedSteps);
            emit(EventEnvelope.TRACE_COMPLETED, p);
        } finally {
            TraceContext.close();
        }
    }

    private void emit(String type, Map<String, Object> payload) {
        RelayEventsUseCase target = relay.get();
        if (target == null) {
            return;
        }
        try {
            target.relay(new EventEnvelope(UUID.randomUUID().toString(), type, Instant.now(), payload));
        } catch (RuntimeException e) {
            // La telemetría nunca rompe una operación.
        }
    }

    /** Para tests: interfaces trazadas de un bean ya envuelto. */
    static List<Class<?>> proxiedInterfaces(Object bean) {
        return isTraced(bean) ? List.of(bean.getClass().getInterfaces()) : new ArrayList<>();
    }
}
