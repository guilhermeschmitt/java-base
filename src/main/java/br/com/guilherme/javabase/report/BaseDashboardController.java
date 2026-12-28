package br.com.guilherme.javabase.report;

import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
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
 * Rotas das dashboards. O projeto estende, anota com {@code @RestController} e {@code @RequestMapping} e informa o
 * recurso da permissao (o mesmo dos relatorios). Listar, ler e marcar a propria padrao pedem {@code READ_<recurso>};
 * criar, {@code CREATE_}; alterar, {@code UPDATE_}; excluir, {@code DELETE_}.
 */
public abstract class BaseDashboardController {

    private static final Set<String> CLIENT_ROLES = Set.of("CLIENT_ADMIN", "CLIENT_USER");

    private @Autowired AccessGuard accessGuard;

    private final BaseDashboardService<?> service;

    protected BaseDashboardController(final BaseDashboardService<?> service) {
        this.service = service;
    }

    /** Recurso da permissao, em maiusculas (ex.: {@code FLOW_REPORTS}). */
    protected abstract String getResourceCode();

    /** Papeis que usam as dashboards; a permissao do token vale junto. */
    protected Set<String> getAllowedRoles() {
        return CLIENT_ROLES;
    }

    protected final void checkAccess(final ControllerMethodsCore operation) {
        accessGuard.checkAccess(getResourceCode(), operation, getAllowedRoles());
    }

    @GetMapping
    public ResponseEntity<DashboardDtos.Listing> list() {
        checkAccess(ControllerMethodsCore.GET);
        return ResponseEntity.ok(service.list());
    }

    @GetMapping("/{id}")
    public ResponseEntity<DashboardDtos.View> get(@PathVariable("id") final Long id) {
        checkAccess(ControllerMethodsCore.GET);
        return ResponseEntity.ok(service.get(id));
    }

    @PostMapping
    public ResponseEntity<DashboardDtos.View> create(@RequestBody @Valid final DashboardDtos.Save dto) {
        checkAccess(ControllerMethodsCore.POST);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(dto));
    }

    @PutMapping("/{id}")
    public ResponseEntity<DashboardDtos.View> update(@PathVariable("id") final Long id,
            @RequestBody @Valid final DashboardDtos.Save dto) {
        checkAccess(ControllerMethodsCore.UPDATE);
        return ResponseEntity.ok(service.update(id, dto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") final Long id) {
        checkAccess(ControllerMethodsCore.DELETE);
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/default")
    public ResponseEntity<Void> setDefault(@PathVariable("id") final Long id) {
        checkAccess(ControllerMethodsCore.GET);
        service.setDefault(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/default")
    public ResponseEntity<Void> clearDefault(@PathVariable("id") final Long id) {
        checkAccess(ControllerMethodsCore.GET);
        service.clearDefault(id);
        return ResponseEntity.noContent().build();
    }
}
