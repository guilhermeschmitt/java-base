package br.com.guilherme.javabase.report;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.transaction.annotation.Transactional;

import br.com.guilherme.javabase.exception.EntityNotFound;
import br.com.guilherme.javabase.exception.EnumErrorMessage;
import br.com.guilherme.javabase.exception.ErrorSeverity;
import br.com.guilherme.javabase.exception.UnauthorizedException;

/**
 * Dashboards. Devolve DTOs: o que cada um pode fazer e o que cada bloco mostra dependem de quem pede. O projeto
 * estende, anota com {@code @Service} e cria a entidade em {@link #newDashboard()}.
 */
public abstract class BaseDashboardService<E extends BaseDashboard> {

    private final BaseSavedReportService<?> reports;
    private final BaseDashboardRepository<E> repository;
    private final ReportUserDirectory directory;

    protected BaseDashboardService(final BaseSavedReportService<?> reports, final BaseDashboardRepository<E> repository,
            final ReportUserDirectory directory) {
        this.reports = reports;
        this.repository = repository;
        this.directory = directory;
    }

    protected abstract E newDashboard();

    /** Quem publica para a empresa: os mesmos que publicam relatorio; o produto que restringe isso la', aqui tambem. */
    protected boolean canPublish(final ReportUser user) {
        return ReportAccess.canPublish(user);
    }

    @Transactional(readOnly = true)
    public DashboardDtos.Listing list() {
        final ReportUser user = ReportService.currentUser();
        final List<E> visible = repository.findVisible(user.clientId(), user.userId());
        final Map<Long, String> names = names(user, visible);
        final List<DashboardDtos.Summary> mine = new ArrayList<>();
        final List<DashboardDtos.Summary> shared = new ArrayList<>();
        for (final E dashboard : visible) {
            final boolean owner = ReportAccess.canEdit(dashboard.getOwnerId(), user);
            (owner ? mine : shared).add(new DashboardDtos.Summary(dashboard.getId(), dashboard.getName(),
                    dashboard.getVisibility(), dashboard.getOwnerId(), names.get(dashboard.getOwnerId()), owner,
                    ReportAccess.canDelete(dashboard.getOwnerId(), dashboard.getVisibility(), user),
                    dashboard.getDefaultFor().contains(user.userId()), dashboard.getBlocks().size()));
        }
        return new DashboardDtos.Listing(mine, shared);
    }

    @Transactional(readOnly = true)
    public DashboardDtos.View get(final Long id) {
        final ReportUser user = ReportService.currentUser();
        return toView(find(id, user), user);
    }

    @Transactional
    public DashboardDtos.View create(final DashboardDtos.Save dto) {
        final ReportUser user = ReportService.currentUser();
        final E dashboard = newDashboard();
        dashboard.setClientId(user.clientId());
        dashboard.setOwnerId(user.userId());
        apply(dashboard, dto, user);
        return toView(repository.save(dashboard), user);
    }

    @Transactional
    public DashboardDtos.View update(final Long id, final DashboardDtos.Save dto) {
        final ReportUser user = ReportService.currentUser();
        final E dashboard = find(id, user);
        if (!ReportAccess.canEdit(dashboard.getOwnerId(), user))
            throw forbidden();
        apply(dashboard, dto, user);
        return toView(repository.saveAndFlush(dashboard), user);
    }

    @Transactional
    public void delete(final Long id) {
        final ReportUser user = ReportService.currentUser();
        final E dashboard = find(id, user);
        if (!ReportAccess.canDelete(dashboard.getOwnerId(), dashboard.getVisibility(), user))
            throw forbidden();
        dashboard.setActive(false);
        repository.save(dashboard);
    }

    /** Cada pessoa tem no maximo uma padrao. */
    @Transactional
    public void setDefault(final Long id) {
        final ReportUser user = ReportService.currentUser();
        final E dashboard = find(id, user);
        repository.findDefaults(user.clientId(), user.userId())
                .forEach(other -> other.getDefaultFor().remove(user.userId()));
        dashboard.getDefaultFor().add(user.userId());
    }

    @Transactional
    public void clearDefault(final Long id) {
        final ReportUser user = ReportService.currentUser();
        find(id, user).getDefaultFor().remove(user.userId());
    }

    // Dashboard que a pessoa nao enxerga responde como se nao existisse.
    private E find(final Long id, final ReportUser user) {
        return repository.findActive(id, user.clientId())
                .filter(dashboard -> ReportAccess.canView(dashboard.getOwnerId(), dashboard.getVisibility(),
                        dashboard.getSharedWith(), user))
                .orElseThrow(() -> new EntityNotFound(ErrorSeverity.ERROR, EnumErrorMessage.ERR_RECORD_NOT_EXIST,
                        "dashboard", id));
    }

    private void apply(final E dashboard, final DashboardDtos.Save dto, final ReportUser user) {
        final ReportVisibility visibility = dto.visibility() == null ? ReportVisibility.PRIVATE : dto.visibility();
        if (visibility == ReportVisibility.COMPANY && !canPublish(user))
            throw forbidden();

        final Set<Long> people = new LinkedHashSet<>(dto.sharedWith() == null ? List.of() : dto.sharedWith());
        people.remove(null);
        people.remove(user.userId());
        // Quem ja' estava continua valendo, mesmo que tenha saido da equipe.
        final Set<Long> allowed = new LinkedHashSet<>(dashboard.getSharedWith());
        directory.staff(user.clientId()).forEach(person -> allowed.add(person.id()));
        if (!allowed.containsAll(people))
            throw ReportDefinitionValidator.invalid("sharedWith has people outside the team");

        final List<DashboardBlock> blocks = dto.blocks().stream().map(block -> block(dashboard, block, user)).toList();
        dashboard.setName(dto.name().strip());
        dashboard.setVisibility(visibility);
        dashboard.getSharedWith().retainAll(people);
        dashboard.getSharedWith().addAll(people);
        dashboard.getBlocks().clear();
        dashboard.getBlocks().addAll(blocks);
    }

    private DashboardBlock block(final E dashboard, final DashboardDtos.Block block, final ReportUser user) {
        final Long id = block.reportId();
        final String key = block.reportKey();
        if ((id == null) == (key == null))
            throw ReportDefinitionValidator.invalid("a block needs either reportId or reportKey");
        // O que ja' estava na dashboard continua valendo, mesmo sem acesso ou excluido.
        final boolean kept = dashboard.getBlocks().stream()
                .anyMatch(old -> Objects.equals(old.getReportId(), id) && Objects.equals(old.getReportKey(), key));
        if (!kept && reports.resolve(id, key, user).status() != DashboardDtos.BlockStatus.OK)
            throw ReportDefinitionValidator.invalid("a block points to a report that is not available");
        return new DashboardBlock(id, key, block.width() == null ? DashboardWidth.FULL : block.width());
    }

    private DashboardDtos.View toView(final E dashboard, final ReportUser user) {
        final boolean owner = ReportAccess.canEdit(dashboard.getOwnerId(), user);
        final List<DashboardDtos.BlockView> blocks = dashboard.getBlocks().stream().map(block -> {
            final BaseSavedReportService.Referenced found = reports.resolve(block.getReportId(), block.getReportKey(),
                    user);
            return new DashboardDtos.BlockView(block.getReportId(), block.getReportKey(), block.getWidth(),
                    found.status(), found.report());
        }).toList();
        return new DashboardDtos.View(dashboard.getId(), dashboard.getName(), dashboard.getVisibility(),
                dashboard.getOwnerId(), names(user, List.of(dashboard)).get(dashboard.getOwnerId()), owner,
                ReportAccess.canDelete(dashboard.getOwnerId(), dashboard.getVisibility(), user),
                dashboard.getDefaultFor().contains(user.userId()),
                owner ? List.copyOf(dashboard.getSharedWith()) : List.of(), restricted(dashboard, user), blocks);
    }

    // So' o dono e' avisado, e so' quando a dashboard esta' dividida com alguem.
    private List<String> restricted(final E dashboard, final ReportUser user) {
        final boolean company = dashboard.getVisibility() == ReportVisibility.COMPANY;
        if (!ReportAccess.canEdit(dashboard.getOwnerId(), user) || !company && dashboard.getSharedWith().isEmpty())
            return List.of();
        return reports.notSeenByAll(
                dashboard.getBlocks().stream().map(DashboardBlock::getReportId).filter(Objects::nonNull).toList(),
                dashboard.getVisibility(), dashboard.getSharedWith(), user);
    }

    private Map<Long, String> names(final ReportUser user, final List<E> dashboards) {
        return dashboards.isEmpty() ? new HashMap<>()
                : directory.names(user.clientId(),
                        dashboards.stream().map(BaseDashboard::getOwnerId).distinct().toList());
    }

    private static UnauthorizedException forbidden() {
        return new UnauthorizedException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INSUFFICIENT_ROLE);
    }
}
