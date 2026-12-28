package br.com.guilherme.javabase.report;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.query.Param;

@NoRepositoryBean
public interface BaseDashboardRepository<E extends BaseDashboard> extends JpaRepository<E, Long> {

    @Query("select d from #{#entityName} d where d.id = :id and d.clientId = :clientId and d.active = true")
    Optional<E> findActive(@Param("id") Long id, @Param("clientId") Long clientId);

    /** As da pessoa, as compartilhadas com ela e as publicadas para a empresa. */
    @Query("select d from #{#entityName} d where d.clientId = :clientId and d.active = true and (d.ownerId = :userId "
            + "or d.visibility = br.com.guilherme.javabase.report.ReportVisibility.COMPANY "
            + "or :userId member of d.sharedWith) order by lower(d.name), d.id")
    List<E> findVisible(@Param("clientId") Long clientId, @Param("userId") Long userId);

    /** Onde a pessoa esta' marcada como padrao (inclusive as que ela deixou de enxergar). */
    @Query("select d from #{#entityName} d where d.clientId = :clientId and :userId member of d.defaultFor")
    List<E> findDefaults(@Param("clientId") Long clientId, @Param("userId") Long userId);
}
