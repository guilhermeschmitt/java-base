package br.com.guilherme.javabase.config;

import java.time.Duration;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

import br.com.guilherme.javabase.report.ReportCatalog;
import br.com.guilherme.javabase.report.ReportRepository;
import br.com.guilherme.javabase.report.ReportService;

/**
 * Motor de relatorios: so' existe no projeto que declara um {@link ReportCatalog}. O tempo limite de cada execucao
 * e' {@code app.reports.timeout} (30s).
 */
@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
@ConditionalOnBean(ReportCatalog.class)
public class ReportAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ReportRepository reportRepository(final DataSource dataSource,
            @Value("${app.reports.timeout:30s}") final Duration timeout) {
        return new ReportRepository(dataSource, timeout);
    }

    @Bean
    @ConditionalOnMissingBean
    public ReportService reportService(final ReportCatalog catalog, final ReportRepository repository) {
        return new ReportService(catalog, repository);
    }
}
