package br.com.guilherme.javabase.exception;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import br.com.guilherme.javabase.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Recusa de {@code @PreAuthorize} vira 403 com o mesmo corpo da checagem por papel. Fica fora do
 * {@link GlobalExceptionHandler} (que nao depende do Spring Security) e vem antes dele, senao o tratamento de erro
 * inesperado responderia 500.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AccessDeniedAdvice {

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(final AccessDeniedException ex,
            final HttpServletRequest request) {
        final HttpStatus status = HttpStatus.FORBIDDEN;
        return ResponseEntity.status(status).body(ErrorResponse.of(status.value(), status.getReasonPhrase(),
                EnumErrorMessage.ERR_INSUFFICIENT_ROLE.getMessage(), request.getRequestURI()));
    }
}
