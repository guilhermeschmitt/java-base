package br.com.guilherme.javabase.report;

import java.util.Set;

/** Regras de quem ve, altera e exclui um relatorio salvo (ja' dentro do mesmo cliente). Puro. */
final class ReportAccess {

    private ReportAccess() {
    }

    static boolean canView(final Long ownerId, final ReportVisibility visibility, final Set<Long> sharedWith,
            final ReportUser user) {
        return canEdit(ownerId, user) || visibility == ReportVisibility.COMPANY || sharedWith.contains(user.userId());
    }

    /** So' o dono altera e compartilha. */
    static boolean canEdit(final Long ownerId, final ReportUser user) {
        return user.userId().equals(ownerId);
    }

    /** O dono; e o {@code CLIENT_ADMIN} nos publicados, para nao sobrar relatorio de quem saiu. */
    static boolean canDelete(final Long ownerId, final ReportVisibility visibility, final ReportUser user) {
        return canEdit(ownerId, user) || user.managesAll() && visibility == ReportVisibility.COMPANY;
    }

    /** Publicar para a empresa e' do {@code CLIENT_ADMIN} e de quem gere algum departamento. */
    static boolean canPublish(final ReportUser user) {
        return user.manager();
    }
}
