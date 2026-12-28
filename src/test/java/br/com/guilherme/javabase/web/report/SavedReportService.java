package br.com.guilherme.javabase.web.report;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import br.com.guilherme.javabase.report.BaseSavedReportService;
import br.com.guilherme.javabase.report.ReportCatalog;
import br.com.guilherme.javabase.report.ReportDtos.Person;
import br.com.guilherme.javabase.report.ReportUserDirectory;
import tools.jackson.databind.ObjectMapper;

@Service
public class SavedReportService extends BaseSavedReportService<SavedReport> {

    public SavedReportService(final ReportCatalog catalog, final SavedReportRepository repository,
            final ObjectMapper objectMapper) {
        super(catalog, repository, new Team(), objectMapper);
    }

    @Override
    protected SavedReport newReport() {
        return new SavedReport();
    }

    /** Em todo cliente: 1 Ana, 2 Bruno, 3 Carla. */
    static final class Team implements ReportUserDirectory {

        private static final Map<Long, String> PEOPLE = Map.of(1L, "Ana", 2L, "Bruno", 3L, "Carla");

        @Override
        public List<Person> staff(final Long clientId) {
            return PEOPLE.entrySet().stream().map(entry -> new Person(entry.getKey(), entry.getValue())).toList();
        }

        @Override
        public Map<Long, String> names(final Long clientId, final Collection<Long> userIds) {
            return userIds.stream().filter(PEOPLE::containsKey)
                    .collect(Collectors.toMap(id -> id, PEOPLE::get));
        }
    }
}
