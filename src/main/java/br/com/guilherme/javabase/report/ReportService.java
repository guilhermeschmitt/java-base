package br.com.guilherme.javabase.report;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.springframework.dao.QueryTimeoutException;
import org.springframework.transaction.annotation.Transactional;

import br.com.guilherme.javabase.exception.BadRequestException;
import br.com.guilherme.javabase.exception.EnumErrorMessage;
import br.com.guilherme.javabase.exception.ErrorSeverity;
import br.com.guilherme.javabase.exception.UnauthorizedException;
import br.com.guilherme.javabase.security.CurrentUserHolder;
import br.com.guilherme.javabase.security.DepartmentScope;

/** Catalogo e execucao. Tudo vale para o cliente e o usuario logados; sem cliente, 403. */
public class ReportService {

    public static final int MAX_ROWS = 5000;

    private final ReportCatalog catalog;
    private final ReportRepository repository;

    public ReportService(final ReportCatalog catalog, final ReportRepository repository) {
        this.catalog = catalog;
        this.repository = repository;
    }

    public ReportCatalog reportCatalog() {
        return catalog;
    }

    public ReportDtos.Catalog catalog() {
        currentUser();
        final List<ReportDtos.Subject> subjects = catalog.subjects().stream()
                .map(subject -> new ReportDtos.Subject(subject.key(), subject.label(), subject.period().key(),
                        subject.fields().stream()
                                .map(field -> new ReportDtos.Field(field.key(), field.label(), field.type(),
                                        field.canGroup(), field.canFilter(),
                                        field.aggregations().stream().sorted().toList(), field.options(),
                                        field.unit()))
                                .toList()))
                .toList();
        return new ReportDtos.Catalog(subjects, DepartmentScope.isManager(), MAX_ROWS);
    }

    /** A definicao ja' passou pelo {@link ReportDefinitionValidator}. */
    @Transactional(readOnly = true)
    public ReportDtos.Result run(final ReportDefinition definition, final ReportDtos.Period period) {
        final ReportUser user = currentUser();
        final ZoneId zone = ZoneId.systemDefault();
        final ReportSql query = ReportSqlBuilder.build(catalog.subject(definition.subject()), definition,
                period.from(), period.to(), user, LocalDateTime.now(zone), zone, MAX_ROWS + 1);
        List<List<Object>> rows;
        try {
            rows = repository.run(query);
        } catch (final QueryTimeoutException e) {
            throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_REPORT_TIMEOUT);
        }
        final boolean truncated = rows.size() > MAX_ROWS;
        if (truncated)
            rows = rows.subList(0, MAX_ROWS);
        return new ReportDtos.Result(query.columns(), ReportLabels.distinguish(rows, query), truncated);
    }

    /** Periodo obrigatorio e em ordem. */
    public static void validatePeriod(final ReportDtos.Period period) {
        if (period == null || period.from() == null || period.to() == null || period.from().isAfter(period.to()))
            throw ReportDefinitionValidator.invalid("period from/to is required");
        try {
            ReportValues.requireYear(period.from());
            ReportValues.requireYear(period.to());
        } catch (final IllegalArgumentException e) {
            throw ReportDefinitionValidator.invalid("period out of range");
        }
    }

    static ReportUser currentUser() {
        final Long clientId = CurrentUserHolder.getClientId();
        final Long userId = CurrentUserHolder.getUserId();
        if (clientId == null || userId == null)
            throw new UnauthorizedException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INSUFFICIENT_ROLE);
        return new ReportUser(userId, clientId, CurrentUserHolder.getRole(), DepartmentScope.departmentId(),
                DepartmentScope.managesAll(), DepartmentScope.isManager(), DepartmentScope.managedDepartmentIds());
    }
}
