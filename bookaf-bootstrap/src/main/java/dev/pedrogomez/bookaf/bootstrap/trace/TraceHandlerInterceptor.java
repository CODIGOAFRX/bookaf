package dev.pedrogomez.bookaf.bootstrap.trace;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** Apunta en la traza HTTP qué controlador la atiende (p. ej. {@code OrderController}). */
public final class TraceHandlerInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        TraceContext.Trace trace = TraceContext.current();
        if (trace != null && handler instanceof HandlerMethod method) {
            trace.drivingAdapter(method.getBeanType().getSimpleName());
        }
        return true;
    }
}
