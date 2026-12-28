package br.com.guilherme.javabase.report;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.transaction.annotation.Transactional;

import br.com.guilherme.javabase.exception.EntityNotFound;
import br.com.guilherme.javabase.exception.EnumErrorMessage;
import br.com.guilherme.javabase.exception.ErrorSeverity;
import br.com.guilherme.javabase.exception.UnauthorizedException;
import tools.jackson.databind.ObjectMapper;

/**
 * Relatorios salvos e padrao. Devolve DTOs: o que cada um pode fazer e ve depende de quem pede. A definicao chega
 * ja' validada pelo {@link ReportDefinitionValidator}. O projeto estende, anota com {@code @Service} e cria a
 * entidade em {@link #newReport()}.
 */
public abstract class BaseSavedReportService<E extends BaseSavedReport> {

    private static final int MAX_NAME = 100;
    private static final String COPY = " (copy)";

    private final ReportCatalog catalog;
    private final BaseSavedReportRepository<E> repository;
    private final ReportUserDirectory directory;
    private final ObjectMapper objectMapper;

    protected BaseSavedReportService(final ReportCatalog catalog, final BaseSavedReportRepository<E> repository,
            final ReportUserDirectory directory, final ObjectMapper objectMapper) {
        this.catalog = catalog;
        this.repository = repository;
        this.directory = directory;
        this.objectMapper = objectMapper;
    }

    protected abstract E newReport();

    @Transactional(readOnly = true)
    public ReportDtos.SavedList list() {
        final ReportUser user = ReportService.currentUser();
        final List<E> visible = repository.findVisible(user.clientId(), user.userId());
        final Map<Long, String> names = names(user, visible);
        final List<ReportDtos.Saved> mine = new ArrayList<>();
        final List<ReportDtos.Saved> shared = new ArrayList<>();
        for (final E report : visible)
            (ReportAccess.canEdit(report.getOwnerId(), user) ? mine : shared).add(toDto(report, user, names));
        return new ReportDtos.SavedList(catalog.standards().stream().map(this::toDto).toList(), mine, shared);
    }

    @Transactional(readOnly = true)
    public ReportDtos.Saved get(final Long id) {
        final ReportUser user = ReportService.currentUser();
        final E report = find(id, user);
        return toDto(report, user, names(user, List.of(report)));
    }

    @Transactional
    public ReportDtos.Saved create(final ReportDtos.SavedSave dto) {
        final ReportUser user = ReportService.currentUser();
        final E report = newReport();
        report.setClientId(user.clientId());
        report.setOwnerId(user.userId());
        apply(report, dto, user);
        return toDto(repository.save(report), user, names(user, List.of(report)));
    }

    @Transactional
    public ReportDtos.Saved update(final Long id, final ReportDtos.SavedSave dto) {
        final ReportUser user = ReportService.currentUser();
        final E report = find(id, user);
        if (!ReportAccess.canEdit(report.getOwnerId(), user))
            throw forbidden();
        apply(report, dto, user);
        // saveAndFlush: a resposta sai com o que foi gravado.
        return toDto(repository.saveAndFlush(report), user, names(user, List.of(report)));
    }

    @Transactional
    public void delete(final Long id) {
        final ReportUser user = ReportService.currentUser();
        final E report = find(id, user);
        if (!ReportAccess.canDelete(report.getOwnerId(), report.getVisibility(), user))
            throw forbidden();
        report.setActive(false);
        repository.save(report);
    }

    @Transactional
    public ReportDtos.Saved cloneSaved(final Long id) {
        final ReportUser user = ReportService.currentUser();
        final E source = find(id, user);
        return copy(source.getName(), source.getDescription(), source.getDefinition(), user);
    }

    @Transactional
    public ReportDtos.Saved cloneStandard(final String key) {
        final ReportUser user = ReportService.currentUser();
        final StandardReport source = catalog.standard(key);
        if (source == null)
            throw new EntityNotFound(ErrorSeverity.ERROR, EnumErrorMessage.ERR_RECORD_NOT_EXIST, "report", key);
        return copy(source.name(), source.description(), objectMapper.writeValueAsString(source.definition()), user);
    }

    /**
     * O relatorio de um bloco de dashboard, para quem pede. Publico (e nao final) porque a chamada passa pelo proxy
     * do projeto.
     */
    @Transactional(readOnly = true)
    public Referenced resolve(final Long reportId, final String reportKey, final ReportUser user) {
        if (reportKey != null) {
            final StandardReport standard = catalog.standard(reportKey);
            return standard == null ? Referenced.MISSING
                    : new Referenced(DashboardDtos.BlockStatus.OK, toDto(standard));
        }
        final E report = repository.findActive(reportId, user.clientId()).orElse(null);
        if (report == null)
            return Referenced.MISSING;
        if (!ReportAccess.canView(report.getOwnerId(), report.getVisibility(), report.getSharedWith(), user))
            return new Referenced(DashboardDtos.BlockStatus.NO_ACCESS, null);
        return new Referenced(DashboardDtos.BlockStatus.OK, toDto(report, user, names(user, List.of(report))));
    }

    /**
     * Nomes dos relatorios (so' os que quem pede enxerga) que alguem com quem a dashboard e' dividida nao ve.
     */
    @Transactional(readOnly = true)
    public List<String> notSeenByAll(final List<Long> reportIds, final ReportVisibility visibility,
            final Set<Long> sharedWith, final ReportUser user) {
        return reportIds.stream().distinct()
                .map(id -> repository.findActive(id, user.clientId()).orElse(null))
                .filter(report -> report != null
                        && ReportAccess.canView(report.getOwnerId(), report.getVisibility(), report.getSharedWith(),
                                user)
                        && !ReportAccess.reachesAll(report.getOwnerId(), report.getVisibility(),
                                report.getSharedWith(), visibility, sharedWith))
                .map(BaseSavedReport::getName).toList();
    }

    /** {@code report} so' com {@code OK}. */
    public record Referenced(DashboardDtos.BlockStatus status, ReportDtos.Saved report) {

        static final Referenced MISSING = new Referenced(DashboardDtos.BlockStatus.MISSING, null);
    }

    /** A equipe do cliente, sem quem pede. */
    @Transactional(readOnly = true)
    public List<ReportDtos.Person> shareOptions() {
        final ReportUser user = ReportService.currentUser();
        return directory.staff(user.clientId()).stream()
                .filter(person -> !person.id().equals(user.userId()))
                .sorted(Comparator.comparing(person -> String.valueOf(person.name()), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // Relatorio que a pessoa nao enxerga responde como se nao existisse.
    private E find(final Long id, final ReportUser user) {
        return repository.findActive(id, user.clientId())
                .filter(report -> ReportAccess.canView(report.getOwnerId(), report.getVisibility(),
                        report.getSharedWith(), user))
                .orElseThrow(() -> new EntityNotFound(ErrorSeverity.ERROR, EnumErrorMessage.ERR_RECORD_NOT_EXIST,
                        "report", id));
    }

    private void apply(final E report, final ReportDtos.SavedSave dto, final ReportUser user) {
        final ReportVisibility visibility = dto.visibility() == null ? ReportVisibility.PRIVATE : dto.visibility();
        if (visibility == ReportVisibility.COMPANY && !ReportAccess.canPublish(user))
            throw forbidden();

        final Set<Long> people = new LinkedHashSet<>(dto.sharedWith() == null ? List.of() : dto.sharedWith());
        people.remove(null);
        people.remove(user.userId());
        // Quem ja' estava continua valendo, mesmo que tenha saido da equipe.
        final Set<Long> allowed = new LinkedHashSet<>(report.getSharedWith());
        directory.staff(user.clientId()).forEach(person -> allowed.add(person.id()));
        if (!allowed.containsAll(people))
            throw ReportDefinitionValidator.invalid("sharedWith has people outside the team");

        report.setName(dto.name().strip());
        report.setDescription(dto.description() == null ? "" : dto.description().strip());
        report.setDefinition(objectMapper.writeValueAsString(dto.definition()));
        report.setVisibility(visibility);
        report.getSharedWith().retainAll(people);
        report.getSharedWith().addAll(people);
    }

    private ReportDtos.Saved copy(final String name, final String description, final String definition,
            final ReportUser user) {
        final E clone = newReport();
        clone.setClientId(user.clientId());
        clone.setOwnerId(user.userId());
        clone.setName(name.substring(0, Math.min(name.length(), MAX_NAME - COPY.length())) + COPY);
        clone.setDescription(description == null ? "" : description);
        clone.setDefinition(definition);
        clone.setVisibility(ReportVisibility.PRIVATE);
        return toDto(repository.save(clone), user, names(user, List.of(clone)));
    }

    private Map<Long, String> names(final ReportUser user, final List<E> reports) {
        return reports.isEmpty() ? new HashMap<>()
                : directory.names(user.clientId(), reports.stream().map(BaseSavedReport::getOwnerId).distinct().toList());
    }

    private ReportDtos.Saved toDto(final E report, final ReportUser user, final Map<Long, String> names) {
        final ReportDefinition definition = objectMapper.readValue(report.getDefinition(), ReportDefinition.class);
        final boolean owner = ReportAccess.canEdit(report.getOwnerId(), user);
        return new ReportDtos.Saved(report.getId(), null, report.getName(), report.getDescription(), definition,
                report.getVisibility(), report.getOwnerId(), names.get(report.getOwnerId()), owner,
                ReportAccess.canDelete(report.getOwnerId(), report.getVisibility(), user),
                owner ? List.copyOf(report.getSharedWith()) : List.of(),
                ReportDefinitionValidator.invalidFields(catalog, definition));
    }

    private ReportDtos.Saved toDto(final StandardReport report) {
        return new ReportDtos.Saved(null, report.key(), report.name(), report.description(), report.definition(),
                ReportVisibility.COMPANY, null, null, false, false, List.of(), List.of());
    }

    private static UnauthorizedException forbidden() {
        return new UnauthorizedException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INSUFFICIENT_ROLE);
    }
}
