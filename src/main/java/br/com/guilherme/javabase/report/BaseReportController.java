package br.com.guilherme.javabase.report;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import br.com.guilherme.javabase.controller.ControllerMethodsCore;
import br.com.guilherme.javabase.security.AccessGuard;
import jakarta.validation.Valid;

/**
 * Rotas dos relatorios. O projeto estende, anota com {@code @RestController} e {@code @RequestMapping} e informa o
 * recurso da permissao. Catalogo e execucao pedem {@code READ_<recurso>}.
 */
public abstract class BaseReportController {

    private static final Set<String> CLIENT_ROLES = Set.of("CLIENT_ADMIN", "CLIENT_USER");

    private @Autowired AccessGuard accessGuard;

    private final ReportService reportService;

    protected BaseReportController(final ReportService reportService) {
        this.reportService = reportService;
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

    private ReportDtos.Result execute(final ReportDtos.RunRequest request) {
        checkAccess(ControllerMethodsCore.GET);
        ReportDefinitionValidator.validate(reportService.reportCatalog(), request.definition(), true);
        ReportService.validatePeriod(request.period());
        return reportService.run(request.definition(), request.period());
    }
}
