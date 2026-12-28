package br.com.guilherme.javabase.report;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.query.Param;

@NoRepositoryBean
public interface BaseSavedReportRepository<E extends BaseSavedReport> extends JpaRepository<E, Long> {

    @Query("select r from #{#entityName} r where r.id = :id and r.clientId = :clientId and r.active = true")
    Optional<E> findActive(@Param("id") Long id, @Param("clientId") Long clientId);

    /** Os da pessoa, os compartilhados com ela e os publicados para a empresa. */
    @Query("select r from #{#entityName} r where r.clientId = :clientId and r.active = true and (r.ownerId = :userId "
            + "or r.visibility = br.com.guilherme.javabase.report.ReportVisibility.COMPANY "
            + "or :userId member of r.sharedWith) order by lower(r.name), r.id")
    List<E> findVisible(@Param("clientId") Long clientId, @Param("userId") Long userId);
}
