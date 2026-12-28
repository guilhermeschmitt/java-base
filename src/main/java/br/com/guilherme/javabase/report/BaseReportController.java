package br.com.guilherme.javabase.report;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import br.com.guilherme.javabase.controller.ControllerMethodsCore;
import br.com.guilherme.javabase.security.AccessGuard;
import jakarta.validation.Valid;

/**
 * Rotas dos relatorios. O projeto estende, anota com {@code @RestController} e {@code @RequestMapping} e informa o
 * recurso da permissao. Catalogo, execucao e leitura pedem {@code READ_<recurso>}; criar e clonar,
 * {@code CREATE_}; alterar, {@code UPDATE_}; excluir, {@code DELETE_}.
 */
public abstract class BaseReportController {

    private static final Set<String> CLIENT_ROLES = Set.of("CLIENT_ADMIN", "CLIENT_USER");

    private static final MediaType XLSX = MediaType
            .parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private @Autowired AccessGuard accessGuard;

    private final ReportService reportService;

    private final BaseSavedReportService<?> savedService;

    protected BaseReportController(final ReportService reportService, final BaseSavedReportService<?> savedService) {
        this.reportService = reportService;
        this.savedService = savedService;
    }

    /** Recurso da permissao, em maiusculas (ex.: {@code FLOW_REPORTS}). */
    protected abstract String getResourceCode();

    /** Papeis que usam os relatorios; a permissao do token vale junto. */
    protected Set<String> getAllowedRoles() {
        return CLIENT_ROLES;
    }

    protected final void checkAccess(final ControllerMethodsCore operation) {
        accessGuard.checkAccess(getResourceCode(), operation, getAllowedRoles());
    }

    @GetMapping("/catalog")
    public ResponseEntity<ReportDtos.Catalog> catalog() {
        checkAccess(ControllerMethodsCore.GET);
        return ResponseEntity.ok(reportService.catalog());
    }

    @PostMapping("/run")
    public ResponseEntity<ReportDtos.Result> run(@RequestBody @Valid final ReportDtos.RunRequest request) {
        return ResponseEntity.ok(execute(request));
    }

    @PostMapping("/run/csv")
    public ResponseEntity<byte[]> runCsv(@RequestBody @Valid final ReportDtos.RunRequest request) {
        final ReportDtos.Result result = execute(request);
        final String csv = ReportCsv.write(reportService.reportCatalog().subject(request.definition().subject()),
                result);
        return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"report.csv\"")
                .header("X-Report-Truncated", String.valueOf(result.truncated()))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    /** O mesmo resultado em planilha: {@code .xlsx} com as celulas tipadas. */
    @PostMapping("/run/xlsx")
    public ResponseEntity<byte[]> runXlsx(@RequestBody @Valid final ReportDtos.RunRequest request) {
        final ReportDtos.Result result = execute(request);
        final byte[] xlsx = ReportXlsx.write(reportService.reportCatalog().subject(request.definition().subject()),
                result);
        return ResponseEntity.ok().contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"report.xlsx\"")
                .header("X-Report-Truncated", String.valueOf(result.truncated()))
                .body(xlsx);
    }

    @GetMapping("/saved")
    public ResponseEntity<ReportDtos.SavedList> saved() {
        checkAccess(ControllerMethodsCore.GET);
        return ResponseEntity.ok(savedService.list());
    }

    @GetMapping("/saved/{id}")
    public ResponseEntity<ReportDtos.Saved> savedById(@PathVariable("id") final Long id) {
        checkAccess(ControllerMethodsCore.GET);
        return ResponseEntity.ok(savedService.get(id));
    }

    @PostMapping("/saved")
    public ResponseEntity<ReportDtos.Saved> create(@RequestBody @Valid final ReportDtos.SavedSave dto) {
        checkAccess(ControllerMethodsCore.POST);
        ReportDefinitionValidator.validate(reportService.reportCatalog(), dto.definition(), false);
        return ResponseEntity.status(HttpStatus.CREATED).body(savedService.create(dto));
    }

    @PutMapping("/saved/{id}")
    public ResponseEntity<ReportDtos.Saved> update(@PathVariable("id") final Long id,
            @RequestBody @Valid final ReportDtos.SavedSave dto) {
        checkAccess(ControllerMethodsCore.UPDATE);
        ReportDefinitionValidator.validate(reportService.reportCatalog(), dto.definition(), false);
        return ResponseEntity.ok(savedService.update(id, dto));
    }

    @DeleteMapping("/saved/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") final Long id) {
        checkAccess(ControllerMethodsCore.DELETE);
        savedService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/saved/{id}/clone")
    public ResponseEntity<ReportDtos.Saved> cloneSaved(@PathVariable("id") final Long id) {
        checkAccess(ControllerMethodsCore.POST);
        return ResponseEntity.status(HttpStatus.CREATED).body(savedService.cloneSaved(id));
    }

    @PostMapping("/standard/{key}/clone")
    public ResponseEntity<ReportDtos.Saved> cloneStandard(@PathVariable("key") final String key) {
        checkAccess(ControllerMethodsCore.POST);
        return ResponseEntity.status(HttpStatus.CREATED).body(savedService.cloneStandard(key));
    }

    @GetMapping("/share-options")
    public ResponseEntity<List<ReportDtos.Person>> shareOptions() {
        checkAccess(ControllerMethodsCore.GET);
        return ResponseEntity.ok(savedService.shareOptions());
    }

    private ReportDtos.Result execute(final ReportDtos.RunRequest request) {
        checkAccess(ControllerMethodsCore.GET);
        ReportDefinitionValidator.validate(reportService.reportCatalog(), request.definition(), true);
        ReportService.validatePeriod(request.period());
        return reportService.run(request.definition(), request.period());
    }
}
