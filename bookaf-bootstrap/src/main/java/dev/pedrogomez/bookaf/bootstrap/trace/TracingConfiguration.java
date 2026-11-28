package dev.pedrogomez.bookaf.bootstrap.trace;

import dev.pedrogomez.bookaf.application.port.in.RelayEventsUseCase;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Trazado de puertos (§6, ADR 0004): tracer, post-procesador de beans, filtro HTTP e interceptor. */
@Configuration(proxyBeanMethods = false)
public class TracingConfiguration {

    /** Estático: los {@code BeanPostProcessor} se crean antes que el resto de beans. */
    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static PortTracer portTracer(ObjectProvider<RelayEventsUseCase> relay, Environment environment) {
        boolean cli = environment.acceptsProfiles(Profiles.of("cli"));
        Thread cliThread = Thread.currentThread(); // el hilo main que arranca el contexto y luego ejecuta la CLI
        return new PortTracer(relay::getIfAvailable, () -> cli && Thread.currentThread() == cliThread);
    }

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static PortTracingPostProcessor portTracingPostProcessor(PortTracer portTracer) {
        return new PortTracingPostProcessor(portTracer);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class Web implements WebMvcConfigurer {

        @Bean
        FilterRegistrationBean<TraceFilter> traceFilter(PortTracer portTracer) {
            FilterRegistrationBean<TraceFilter> registration = new FilterRegistrationBean<>(new TraceFilter(portTracer));
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10); // después del RequestIdFilter
            registration.addUrlPatterns("/api/*");
            return registration;
        }

        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(new TraceHandlerInterceptor()).addPathPatterns("/api/**");
        }
    }
}
