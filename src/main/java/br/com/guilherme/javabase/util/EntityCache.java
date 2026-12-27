package br.com.guilherme.javabase.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import br.com.guilherme.javabase.domain.ClientBaseId;

/**
 * Nome e chave do cache de GET por id: cache = nome simples da entidade; chave = {@code clientId:id} para
 * {@link ClientBaseId} (um hit nunca cruza clientes), ou so' {@code id} para as de catalogo.
 */
public final class EntityCache {

    private static final Logger LOG = LoggerFactory.getLogger(EntityCache.class);

    private EntityCache() {
    }

    public static String key(final Class<?> type, final Object id, final Long clientId) {
        return ClientBaseId.class.isAssignableFrom(type) ? clientId + ":" + id : String.valueOf(id);
    }

    /**
     * Remove a entrada depois do commit (antes dele, outra requisicao a preencheria com o valor antigo). O CRUD
     * generico e o {@code @PostUpdate} das entidades ja' cuidam disso; chame so' depois de um update em massa
     * ({@code @Modifying}), que nao passa por eles.
     */
    public static void evictAfterCommit(final Class<?> type, final Object id, final Long clientId) {
        if (CacheHolder.getCacheManager() == null)
            return;

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evict(type, id, clientId);
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evict(type, id, clientId);
            }
        });
    }

    // Falha no cache nao desfaz uma escrita que ja' foi confirmada: a entrada vence pelo TTL.
    private static void evict(final Class<?> type, final Object id, final Long clientId) {
        try {
            final CacheManager manager = CacheHolder.getCacheManager();
            final Cache cache = manager.getCache(type.getSimpleName());
            if (cache != null)
                cache.evict(key(type, id, clientId));
        } catch (final RuntimeException e) {
            LOG.warn("Nao foi possivel limpar o cache de {} {}", type.getSimpleName(), id, e);
        }
    }
}
