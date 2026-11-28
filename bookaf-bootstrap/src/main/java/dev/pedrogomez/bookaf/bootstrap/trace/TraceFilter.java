package dev.pedrogomez.bookaf.bootstrap.trace;

import dev.pedrogomez.bookaf.adapter.in.rest.RequestIdFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.util.UUID;

/**
 * Abre la traza de cada petición a {@code /api/**} con su {@code X-Request-Id} (que ya garantiza el
 * {@link RequestIdFilter}, que va antes) y la cierra al terminar emitiendo el paso {@code DRIVING_ADAPTER}
 * ({@code REST}, {@code "POST /api/orders"}) y {@code trace.completed}. El stream SSE no se traza.
 */
public final class TraceFilter extends OncePerRequestFilter {

    private final PortTracer tracer;

    public TraceFilter(PortTracer tracer) {
        this.tracer = tracer;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !path.startsWith("/api/") || path.startsWith("/api/events/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = request.getHeader(RequestIdFilter.HEADER);
        TraceContext.Trace trace = tracer.openRest(requestId == null ? UUID.randomUUID().toString() : requestId);
        boolean failed = true;
        try {
            chain.doFilter(request, response);
            failed = response.getStatus() >= 400;
        } finally {
            Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            String path = pattern instanceof String p ? p : request.getRequestURI();
            tracer.closeRest(trace, request.getMethod() + " " + path, failed);
        }
    }
}
