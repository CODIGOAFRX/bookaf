package dev.pedrogomez.bookaf.bootstrap.trace;

import org.springframework.beans.factory.config.BeanPostProcessor;

import java.util.List;

/**
 * Envuelve en un proxy de {@link PortTracer} todo bean que implemente <b>una</b> interfaz de puerto trazable
 * (los repositorios en memoria o JPA, el publicador de eventos, el simulador...). Los servicios que implementan varias
 * (p. ej. {@code OrderService}) se exponen ya envueltos por interfaz desde la configuración, para que cada interfaz
 * tenga un único bean candidato; aquí se dejan tal cual.
 */
public final class PortTracingPostProcessor implements BeanPostProcessor {

    private final PortTracer tracer;

    public PortTracingPostProcessor(PortTracer tracer) {
        this.tracer = tracer;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (PortTracer.isTraced(bean)) {
            return bean;
        }
        List<Class<?>> ports = PortTracer.tracedPortInterfaces(bean.getClass());
        if (ports.size() != 1) {
            return bean;
        }
        return tracer.wrap(bean, ports);
    }
}
