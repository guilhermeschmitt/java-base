package br.com.guilherme.javabase.report;

import java.util.LinkedHashSet;
import java.util.Set;

import br.com.guilherme.javabase.domain.ClientBaseId;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;

/**
 * Relatorio salvo. O projeto declara a entidade ({@code @Entity @Table(name = "saved_reports")}) e cria, por
 * migracao, essa tabela e a {@code report_shares} (ver CLAUDE.md). Guarda so' a consulta, nunca o resultado.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class BaseSavedReport extends ClientBaseId {

    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", nullable = false, length = 500)
    private String description;

    /** {@link ReportDefinition} em JSON. */
    @Column(name = "definition", nullable = false, columnDefinition = "text")
    private String definition;

    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 10)
    private ReportVisibility visibility;

    /** Pessoas com quem o dono compartilhou. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "report_shares", joinColumns = @JoinColumn(name = "report_id"))
    @Column(name = "user_id", nullable = false)
    private Set<Long> sharedWith = new LinkedHashSet<>();
}
