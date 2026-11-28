package dev.pedrogomez.bookaf.adapter.in.rest;

import dev.pedrogomez.bookaf.application.port.in.AccountNotFoundException;
import dev.pedrogomez.bookaf.application.port.in.IdempotencyConflictException;
import dev.pedrogomez.bookaf.application.port.in.NotOrderOwnerException;
import dev.pedrogomez.bookaf.application.port.in.OrderRejectedException;
import dev.pedrogomez.bookaf.domain.book.MarketHaltedException;
import dev.pedrogomez.bookaf.domain.book.UnknownTickerException;
import dev.pedrogomez.bookaf.domain.order.InvalidOrderException;
import dev.pedrogomez.bookaf.domain.order.OrderNotFoundException;
import dev.pedrogomez.bookaf.domain.shared.DomainException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Errores RFC 9457 ({@code application/problem+json}): {@code type = urn:bookaf:problem:<code-kebab>}, {@code title},
 * {@code status}, {@code detail}, {@code instance} y las extensiones {@code code} y {@code requestId}.
 * Mapeo: validación 400, no propietario 403, no encontrado 404, halt 409, riesgo e idempotencia conflictiva 422.
 */
@RestControllerAdvice(basePackageClasses = ApiExceptionHandler.class)
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    private static final MediaType PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON;
    private static final System.Logger LOG = System.getLogger(ApiExceptionHandler.class.getName());

    // ------------------------------------------------------------------ dominio y aplicación

    @ExceptionHandler(OrderRejectedException.class)
    ResponseEntity<ProblemDetail> riskRejected(OrderRejectedException e, HttpServletRequest request) {
        ProblemDetail problem = problem(HttpStatus.UNPROCESSABLE_CONTENT, e.code(), "Orden rechazada por el riesgo pre-trade",
                e.detail(), request);
        problem.setProperty("reason", e.reason().name());
        if (e.order() != null) {
            problem.setProperty("order", RestMapper.toDto(e.order()));
        }
        return respond(problem);
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    ResponseEntity<ProblemDetail> idempotencyConflict(IdempotencyConflictException e, HttpServletRequest request) {
        return respond(problem(HttpStatus.UNPROCESSABLE_CONTENT, e.code(),
                "Idempotency-Key reutilizada con otra orden", e.getMessage(), request));
    }

    @ExceptionHandler(MarketHaltedException.class)
    ResponseEntity<ProblemDetail> halted(MarketHaltedException e, HttpServletRequest request) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, e.code(), "Mercado detenido", e.getMessage(), request);
        problem.setProperty("ticker", e.ticker().symbol());
        e.haltedUntil().ifPresent(until -> problem.setProperty("haltedUntil", until.toString()));
        return respond(problem);
    }

    @ExceptionHandler({OrderNotFoundException.class, AccountNotFoundException.class, UnknownTickerException.class})
    ResponseEntity<ProblemDetail> notFound(DomainException e, HttpServletRequest request) {
        return respond(problem(HttpStatus.NOT_FOUND, e.code(), "Recurso no encontrado", e.getMessage(), request));
    }

    @ExceptionHandler(NotOrderOwnerException.class)
    ResponseEntity<ProblemDetail> notOwner(NotOrderOwnerException e, HttpServletRequest request) {
        return respond(problem(HttpStatus.FORBIDDEN, e.code(), "La orden no pertenece a esta cuenta", e.getMessage(),
                request));
    }

    @ExceptionHandler(InvalidOrderException.class)
    ResponseEntity<ProblemDetail> invalidOrder(InvalidOrderException e, HttpServletRequest request) {
        return respond(problem(HttpStatus.BAD_REQUEST, e.code(), "Orden no válida", e.getMessage(), request));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> invalidArgument(IllegalArgumentException e, HttpServletRequest request) {
        return respond(problem(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, "Petición no válida", e.getMessage(), request));
    }

    /** Cualquier otra regla de negocio incumplida. */
    @ExceptionHandler(DomainException.class)
    ResponseEntity<ProblemDetail> domain(DomainException e, HttpServletRequest request) {
        return respond(problem(HttpStatus.UNPROCESSABLE_CONTENT, e.code(), "Operación no permitida", e.getMessage(),
                request));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e, HttpServletRequest request) {
        LOG.log(System.Logger.Level.ERROR, "Error no controlado en " + request.getRequestURI(), e);
        return respond(problem(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR, "Error interno",
                "Algo ha fallado en el servidor. Prueba de nuevo en unos segundos.", request));
    }

    // ------------------------------------------------------------------ errores de Spring MVC

    /** Unifica los errores propios de Spring MVC (400, 404, 405, 415…) con el mismo formato y textos en español. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest webRequest) {
        HttpServletRequest request = ((NativeWebRequest) webRequest).getNativeRequest(HttpServletRequest.class);
        int status = statusCode.value();
        String code = switch (ex) {
            case NoResourceFoundException ignored -> NOT_FOUND;
            case HttpRequestMethodNotSupportedException ignored -> "METHOD_NOT_ALLOWED";
            case HttpMediaTypeNotSupportedException ignored -> "UNSUPPORTED_MEDIA_TYPE";
            default -> status == 400 ? VALIDATION_ERROR : HttpStatus.valueOf(status).name();
        };
        String title = switch (status) {
            case 400 -> "Petición no válida";
            case 404 -> "Recurso no encontrado";
            case 405 -> "Método no permitido";
            case 406 -> "Formato de respuesta no disponible";
            case 415 -> "Tipo de contenido no admitido";
            default -> status >= 500 ? "Error interno" : "Petición rechazada";
        };
        ProblemDetail problem = problem(statusCode, code, title, detailOf(ex), request);
        if (ex instanceof MethodArgumentNotValidException invalid) {
            List<Map<String, String>> errors = invalid.getBindingResult().getFieldErrors().stream()
                    .map(fe -> Map.of("field", fe.getField(),
                            "message", fe.getDefaultMessage() == null ? "Valor no válido" : fe.getDefaultMessage()))
                    .toList();
            problem.setProperty("errors", errors);
        }
        HttpHeaders out = new HttpHeaders();
        out.addAll(headers);
        out.setContentType(PROBLEM_JSON);
        return ResponseEntity.status(statusCode).headers(out).body(problem);
    }

    private static String detailOf(Exception ex) {
        return switch (ex) {
            case MethodArgumentNotValidException invalid -> invalid.getBindingResult().getFieldErrors().stream()
                    .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                    .reduce((a, b) -> a + "; " + b)
                    .orElse("Hay campos no válidos");
            case HttpMessageNotReadableException ignored ->
                    "El cuerpo de la petición falta, no es JSON válido o tiene tipos incorrectos";
            case MissingServletRequestParameterException missing ->
                    "Falta el parámetro obligatorio «" + missing.getParameterName() + "»";
            case MissingRequestHeaderException missing ->
                    "Falta la cabecera obligatoria «" + missing.getHeaderName() + "»";
            case MethodArgumentTypeMismatchException mismatch ->
                    "Valor no válido para «" + mismatch.getName() + "»: " + mismatch.getValue();
            case NoResourceFoundException ignored -> "No existe ese recurso";
            case HttpRequestMethodNotSupportedException method ->
                    "El método " + method.getMethod() + " no está permitido aquí";
            case HttpMediaTypeNotSupportedException ignored -> "Envía el cuerpo como application/json";
            default -> "La petición no se ha podido procesar";
        };
    }

    // ------------------------------------------------------------------ utilidades

    static ProblemDetail problem(HttpStatusCode status, String code, String title, String detail,
                                 HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:bookaf:problem:" + kebab(code)));
        problem.setTitle(title);
        if (request != null) {
            problem.setInstance(URI.create(request.getRequestURI()));
            String requestId = RequestIdFilter.requestIdOf(request);
            if (requestId != null) {
                problem.setProperty("requestId", requestId);
            }
        }
        problem.setProperty("code", code);
        return problem;
    }

    static String kebab(String code) {
        return code.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).contentType(PROBLEM_JSON).body(problem);
    }
}
