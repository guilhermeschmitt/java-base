package br.com.guilherme.javabase.report;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corpos da API de dashboards (contrato em tarefas/105-108-contrato-api.md). */
public final class DashboardDtos {

    public static final int MAX_BLOCKS = 12;

    private DashboardDtos() {
    }

    /** {@code width} ausente = {@code FULL}. */
    public record Block(Long reportId, @Size(max = 100) String reportKey, DashboardWidth width) {
    }

    public record Save(@NotBlank @Size(max = 100) String name,
            @NotNull @Size(max = MAX_BLOCKS) List<@NotNull @Valid Block> blocks, ReportVisibility visibility,
            List<Long> sharedWith) {
    }

    /** {@code report} so' vem com {@code OK}: sem acesso, nem o nome sai. */
    public record BlockView(Long reportId, String reportKey, DashboardWidth width, BlockStatus status,
            ReportDtos.Saved report) {
    }

    public record View(Long id, String name, ReportVisibility visibility, Long ownerId, String ownerName,
            boolean canEdit, boolean canDelete, boolean isDefault, List<Long> sharedWith,
            List<String> restrictedReports, List<BlockView> blocks) {
    }

    public record Summary(Long id, String name, ReportVisibility visibility, Long ownerId, String ownerName,
            boolean canEdit, boolean canDelete, boolean isDefault, int blockCount) {
    }

    public record Listing(List<Summary> mine, List<Summary> shared) {
    }

    public enum BlockStatus {
        OK, NO_ACCESS, MISSING
    }
}
