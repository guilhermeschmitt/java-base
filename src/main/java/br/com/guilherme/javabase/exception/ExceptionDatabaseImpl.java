package br.com.guilherme.javabase.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import br.com.guilherme.javabase.config.ExceptionDatabaseAutoConfiguration;

/**
 * Traduz excecoes lancadas pela camada de persistencia em excecoes de negocio conhecidas,
 * para que o {@link GlobalExceptionHandler} sempre devolva uma resposta consistente.
 *
 * <p>Registrada como bean via {@link ExceptionDatabaseAutoConfiguration}, e nao com
 * {@code @Component}: o component-scan padrao de uma aplicacao consumidora cobre apenas o
 * pacote dela mesma (ex.: {@code br.com.guilherme.javatest}), nunca alcancando
 * {@code br.com.guilherme.javabase} por conta propria.
 */
public class ExceptionDatabaseImpl {

    private static final Logger log = LoggerFactory.getLogger(ExceptionDatabaseImpl.class);

    public RuntimeException translateMessageDatabase(final Exception e) {
        if (e instanceof final BusinessException businessException)
            return businessException;

        if (e instanceof final DataIntegrityViolationException integrityViolation) {
            // Restricao e valor do banco ficam no log, nao na resposta.
            log.warn("Constraint violation: {}", integrityViolation.getMostSpecificCause().getMessage());
            return new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_RECORD_DOES_NOT_ALLOW);
        }

        if (e instanceof OptimisticLockingFailureException)
            return new UpdateError(ErrorSeverity.ERROR, EnumErrorMessage.ERR_EDIT_NOT_ALLOWED_IN_CONTEXT);

        return new RuntimeException(e.getMessage(), e);
    }
}
