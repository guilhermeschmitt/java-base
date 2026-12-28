package br.com.guilherme.javabase.report;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Um bloco: aponta para um relatorio salvo ({@code reportId}) ou padrao ({@code reportKey}), nunca os dois. */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class DashboardBlock {

    @Column(name = "report_id")
    private Long reportId;

    @Column(name = "report_key", length = 100)
    private String reportKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "width", nullable = false, length = 5)
    private DashboardWidth width;
}
