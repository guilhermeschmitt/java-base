package br.com.guilherme.javabase.report;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** Executa a consulta montada pelo {@link ReportSqlBuilder}, com tempo limite. */
public class ReportRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public ReportRepository(final DataSource dataSource, final Duration timeout) {
        final JdbcTemplate template = new JdbcTemplate(dataSource);
        template.setQueryTimeout((int) Math.max(1, timeout.toSeconds()));
        jdbc = new NamedParameterJdbcTemplate(template);
    }

    List<List<Object>> run(final ReportSql query) {
        return jdbc.query(query.sql(), new MapSqlParameterSource(query.params()), (row, number) -> {
            final List<Object> values = new ArrayList<>(query.columns().size());
            for (int i = 1; i <= query.columns().size(); i++)
                values.add(row.getObject(i));
            return values;
        });
    }
}
