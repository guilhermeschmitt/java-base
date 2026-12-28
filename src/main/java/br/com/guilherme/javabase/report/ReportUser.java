package br.com.guilherme.javabase.report;

import java.util.List;

/**
 * Quem executa o relatorio, para a regra de visibilidade do assunto. Na consulta, os mesmos dados estao nos
 * parametros {@code :clientId}, {@code :userId}, {@code :departmentId} e {@code :managedDepartmentIds}.
 *
 * @param managesAll {@code CLIENT_ADMIN}.
 * @param manager    gere todos ou algum departamento.
 */
public record ReportUser(Long userId, Long clientId, String role, Long departmentId, boolean managesAll,
        boolean manager, List<Long> managedDepartmentIds) {
}
