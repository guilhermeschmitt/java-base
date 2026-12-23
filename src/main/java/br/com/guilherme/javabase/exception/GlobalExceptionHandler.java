package br.com.guilherme.javabase.exception;

import java.util.stream.Collectors;

import br.com.guilherme.javabase.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Handler global registrado automaticamente (ver {@code WebExceptionHandlingAutoConfiguration})
 * em qualquer projeto que dependa desta biblioteca e tenha o Spring MVC no classpath.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(BusinessException ex, HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(ex.httpStatus());
        return ResponseEntity.status(status)
                .body(ErrorResponse.of(status.value(), status.getReasonPhrase(), ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException ex,
            HttpServletRequest request) {
        HttpStatus status = HttpStatus.BAD_REQUEST;
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity.status(status)
                .body(ErrorResponse.of(status.value(), status.getReasonPhrase(), message, request.getRequestURI()));
    }

    /**
     * Parametro de URL/query que nao converte pro tipo do metodo (ex.: valor fora de um enum, texto num id) ou
     * obrigatorio ausente: erro de quem chamou, nao 500.
     */
    @ExceptionHandler({ MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class })
    public ResponseEntity<ErrorResponse> handleBadParameter(Exception ex, HttpServletRequest request) {
        HttpStatus status = HttpStatus.BAD_REQUEST;
        String message = ex instanceof MethodArgumentTypeMismatchException mismatch
                ? "Invalid value for parameter '" + mismatch.getName() + "'"
                : ex.getMessage();
        return ResponseEntity.status(status)
                .body(ErrorResponse.of(status.value(), status.getReasonPhrase(), message, request.getRequestURI()));
    }

    /**
     * Resposta assincrona (ex.: Server-Sent Events) cujo cliente ja' foi embora, ou que estourou o tempo:
     * nao ha' pra quem mandar corpo - e o Content-Type ja' fixado ({@code text/event-stream}) nem aceitaria
     * o {@link ErrorResponse} em JSON do handler generico.
     */
    @ExceptionHandler({ AsyncRequestNotUsableException.class, AsyncRequestTimeoutException.class })
    public ResponseEntity<Void> handleAsyncRequestGone(Exception ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
    }

    /** {@code ?sort=} com um campo que a entidade nao tem. */
    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<ErrorResponse> handleUnknownProperty(PropertyReferenceException ex,
            HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST,
                EnumErrorMessage.ERR_FIELD_NOT_FOUND.getMessage() + ": " + ex.getPropertyName(), request);
    }

    /**
     * Restricao do banco violada no commit da transacao (um update so' descobre o valor duplicado ali, fora do
     * {@code try} do service). Mesmo status do insert; o detalhe do banco fica no log.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex,
            HttpServletRequest request) {
        log.warn("Constraint violation on {} {}: {}", request.getMethod(), request.getRequestURI(),
                ex.getMostSpecificCause().getMessage());
        return response(HttpStatus.BAD_REQUEST, EnumErrorMessage.ERR_RECORD_DOES_NOT_ALLOW.getMessage(), request);
    }

    /** Corpo ausente ou que nao e' um JSON valido para o tipo esperado. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex,
            HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, EnumErrorMessage.ERR_INVALID_VALUE.getMessage() + ": request body",
                request);
    }

    /**
     * O que sobrar. As excecoes do proprio Spring MVC (rota inexistente, metodo ou Content-Type nao aceito,
     * {@code ResponseStatusException}) trazem o status delas; o resto e' erro inesperado: vai para o log com a
     * causa e o cliente recebe uma mensagem generica, sem detalhe interno.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(Exception ex, HttpServletRequest request) {
        if (ex instanceof org.springframework.web.ErrorResponse known && !known.getStatusCode().is5xxServerError())
            return response(known.getStatusCode(), known.getBody().getDetail(), request);

        log.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, EnumErrorMessage.ERR_UNEXPECTED.getMessage(), request);
    }

    private static ResponseEntity<ErrorResponse> response(HttpStatusCode code, String message,
            HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(code.value());
        return ResponseEntity.status(status)
                .body(ErrorResponse.of(status.value(), status.getReasonPhrase(), message, request.getRequestURI()));
    }
}
