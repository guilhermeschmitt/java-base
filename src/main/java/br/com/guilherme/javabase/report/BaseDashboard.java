package br.com.guilherme.javabase.report;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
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
import jakarta.persistence.OrderColumn;
import lombok.Getter;
import lombok.Setter;

/**
 * Dashboard montada pelo usuario. O projeto declara a entidade ({@code @Entity @Table(name = "dashboards")}) e cria,
 * por migracao, essa tabela, a {@code dashboard_blocks}, a {@code dashboard_shares} e a {@code dashboard_defaults}
 * (ver CLAUDE.md). Guarda so' quais relatorios aparecem, nunca o resultado.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class BaseDashboard extends ClientBaseId {

    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 10)
    private ReportVisibility visibility;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "dashboard_blocks", joinColumns = @JoinColumn(name = "dashboard_id"))
    @OrderColumn(name = "position")
    private List<DashboardBlock> blocks = new ArrayList<>();

    /** Pessoas com quem o dono compartilhou. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "dashboard_shares", joinColumns = @JoinColumn(name = "dashboard_id"))
    @Column(name = "user_id", nullable = false)
    private Set<Long> sharedWith = new LinkedHashSet<>();

    /** Pessoas que tem esta como padrao. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "dashboard_defaults", joinColumns = @JoinColumn(name = "dashboard_id"))
    @Column(name = "user_id", nullable = false)
    private Set<Long> defaultFor = new LinkedHashSet<>();
}
