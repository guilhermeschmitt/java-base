package br.com.guilherme.javabase.report;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Pessoas do cliente, que cada projeto le' da propria replica de usuarios. A replica nao tem o filtro automatico:
 * as duas consultas filtram o {@code clientId} informado.
 */
public interface ReportUserDirectory {

    /** Equipe ativa do cliente ({@code CLIENT_ADMIN} e {@code CLIENT_USER}), com quem da' para compartilhar. */
    List<ReportDtos.Person> staff(Long clientId);

    /** Nomes por id, de pessoas do cliente (inclusive inativas). */
    Map<Long, String> names(Long clientId, Collection<Long> userIds);
}
