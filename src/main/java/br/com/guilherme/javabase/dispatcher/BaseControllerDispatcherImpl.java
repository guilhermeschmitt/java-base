package br.com.guilherme.javabase.dispatcher;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.util.CollectionUtils;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.EntityPath;
import com.querydsl.core.types.dsl.PathBuilder;

import br.com.guilherme.javabase.converter.BaseConverterDto;
import br.com.guilherme.javabase.criteria.SearchableFields;
import br.com.guilherme.javabase.domain.BaseEntityInterface;
import br.com.guilherme.javabase.domain.ClientBaseId;
import br.com.guilherme.javabase.dto.BaseDto;
import br.com.guilherme.javabase.dto.BaseDtoBasic;
import br.com.guilherme.javabase.exception.BadRequestException;
import br.com.guilherme.javabase.exception.EnumErrorMessage;
import br.com.guilherme.javabase.exception.ErrorSeverity;
import br.com.guilherme.javabase.exception.UpdateError;
import br.com.guilherme.javabase.service.BaseService;
import br.com.guilherme.javabase.util.CacheHolder;
import br.com.guilherme.javabase.util.EntityCache;
import br.com.guilherme.javabase.util.ResponseUtil;
import br.com.guilherme.javabase.util.SecurityUtils;
import br.com.guilherme.javabase.validator.DtoValidator;

public class BaseControllerDispatcherImpl<D extends BaseDto<I>, U extends BaseDto<I>, P extends BaseDtoBasic, E extends BaseEntityInterface<I>, I extends Serializable, B extends BaseDto<I>>
        extends BaseDispatcherImpl<D, U, P, E, I, B> implements BaseControllerDispatcher<D, U, P, E, I, B> {

    private boolean cacheDisabled;

    public BaseControllerDispatcherImpl(final BaseService<E, I> bsService,
            final BaseConverterDto<D, U, P, E, I, B> baseConverterDto, final EntityPath<E> entityPath) {
        this(bsService, baseConverterDto, entityPath, null);
    }

    public BaseControllerDispatcherImpl(final BaseService<E, I> bsService,
            final BaseConverterDto<D, U, P, E, I, B> baseConverterDto, final EntityPath<E> entityPath,
            final DtoValidator<U, P> validator) {
        super(bsService, baseConverterDto, entityPath, validator);
    }

    @Override
    public ResponseEntity<D> getObject(final I id) {
        // A chave do cache nao leva o usuario e o hit nao passaria pelo validSelectedObject.
        final Cache cache = restrictsSelectedObject() ? null : getCache();
        final String cacheKey = cacheable(cache) ? cacheKey(id, SecurityUtils.getLoggedClientId()) : null;

        if (cacheKey != null) {
            final Cache.ValueWrapper wrapper = cache.get(cacheKey);
            if (wrapper != null) {
                @SuppressWarnings("unchecked")
                final D cached = (D) wrapper.get();
                return ResponseUtil.processResponse(Optional.ofNullable(cached));
            }
        }

        final Optional<E> ent = Optional.ofNullable(service.getOne(id));

        return executeMethod(() -> {
            if (ent.isPresent() && getValidSelectedObject().test(ent.get())) {
                final Optional<D> dto = converter.toDto(ent.get());
                if (cacheKey != null)
                    dto.ifPresent(d -> cache.put(cacheKey, d));
                return ResponseUtil.processResponse(dto);
            }
            return ResponseUtil.noContent();
        });
    }

    @Override
    public ResponseEntity<Page<B>> getObjectList(final Pageable page, final String search) {
        SearchableFields.checkSort(getEntityPath().getType(), page);
        final Page<E> pageItem = service.findAllPredicate(page, verifyCurrentFilter(search));

        return executeMethod(() -> {
            final Page<B> pageDto = converter.toPageDto(pageItem);
            return ResponseUtil.processResponse(pageDto);
        });
    }

    @Override
    public ResponseEntity<Page<B>> getObjectList(final Pageable page, final String search, final List<I> listID) {
        if (!CollectionUtils.isEmpty(listID)) {
            final List<E> found = withinScope(service.getByList(listID));
            return executeMethod(() -> ResponseUtil.processResponse(new PageImpl<>(converter.toListDto(found))));
        }
        return getObjectList(page, search);
    }

    /**
     * O mesmo escopo da listagem sobre o que veio por id: {@code currentFilter}, {@code predicateDefault} e
     * {@code validSelectedObject}. Inativos continuam vindo (a tela resolve o rotulo do que ja foi escolhido).
     */
    private List<E> withinScope(final List<E> found) {
        final List<E> visible = found.stream().filter(getValidSelectedObject()).toList();

        final BooleanBuilder scope = new BooleanBuilder(getCurrentFilter().get()).and(predicateDefault);
        if (!scope.hasValue() || visible.isEmpty())
            return visible;

        final PathBuilder<Object> path = new PathBuilder<>(getEntityPath().getType(), getEntityPath().getMetadata());
        scope.and(path.get("id").in(visible.stream().map(E::getId).toList()));
        final Set<I> allowed = service.findByPredicate(scope).stream().map(E::getId).collect(Collectors.toSet());
        return visible.stream().filter(ent -> allowed.contains(ent.getId())).toList();
    }

    /** Quem nao pode ver o registro tambem nao o grava nem o exclui. */
    private boolean isInScope(final E ent) {
        return !withinScope(List.of(ent)).isEmpty();
    }

    @Override
    public ResponseEntity<D> postObject(final P dto, final Boolean response, final Boolean responseID) {
        return executeMethod(() -> {
            if (validator != null)
                validator.validateCreate(dto);

            final Function<E, Optional<D>> convertFunction = getConvertFunction(response, responseID);
            final Optional<E> insertedEnt = processPost(dto);

            insertedEnt.ifPresent(this::cachePut);

            final Optional<D> optD = insertedEnt.map(convertFunction::apply).filter(Optional::isPresent).map(Optional::get);

            return ResponseUtil.processResponsePost(optD);
        });
    }

    @Override
    public ResponseEntity<D> updateObject(final I id, final U dto, final Boolean response, final Boolean responseID) {
        if (Objects.isNull(id))
            throw new UpdateError(ErrorSeverity.FATAL, EnumErrorMessage.ERR_ID_NOT_INFORMED);
        if (!id.equals(dto.getId()))
            throw new UpdateError(ErrorSeverity.FATAL, EnumErrorMessage.ERR_NOT_ALLOWED);

        final E ent = service.getOne(id);

        if (!isInScope(ent))
            return ResponseUtil.noContent();

        if (dto.getUpdatedAt() != null && ent.getUpdatedAt() != null && dto.getUpdatedAt().isBefore(ent.getUpdatedAt()))
            throw new UpdateError(ErrorSeverity.ERROR, EnumErrorMessage.ERR_STALE_UPDATE);

        if (validator != null)
            validator.validateUpdate(dto);

        final Function<E, Optional<D>> convertFunction = getConvertFunction(response, responseID);

        return executeMethod(() -> {
            final Optional<E> updatedEnt = converter.fromDtoU(dto, ent).map(this::executeEventUpdate);
            updatedEnt.ifPresent(this::cachePut);
            return ResponseUtil.processResponsePut(updatedEnt.map(convertFunction::apply).filter(Optional::isPresent).map(Optional::get));
        });
    }

    @Override
    public ResponseEntity<Object> deleteObject(final I id) {
        final E ent = service.getOne(id);

        if (!isInScope(ent))
            return ResponseUtil.noContent();

        if (event.containsKey(DBEventType.BEFORE_DELETE))
            event.get(DBEventType.BEFORE_DELETE).apply(ent);

        service.deleteById(id);
        cacheEvict(id);

        if (event.containsKey(DBEventType.AFTER_DELETE))
            event.get(DBEventType.AFTER_DELETE).apply(ent);

        return ResponseUtil.ok();
    }

    /**
     * {@code GET <recurso>/unique}: {@code { "unique": true|false }} - se nenhum outro registro (inativos
     * inclusos, mesmo filtro de tenant das outras consultas) tem {@code value} em {@code field}, dentro do
     * escopo que {@code rules} declara pra esse campo. {@code id} exclui o proprio registro (edicao). Campo
     * fora de {@code rules} = 400.
     */
    @Override
    public ResponseEntity<Map<String, Boolean>> checkUnique(final Map<String, Map<String, String>> rules,
            final String field, final String value, final I id, final Map<String, String> params) {
        final Map<String, String> scope = rules.get(field);
        if (scope == null)
            throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INVALID_VALUE, "field");
        if (value.isBlank())
            throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_PARAMETER_BLANK, "value");

        final boolean taken = service.existsByPredicate(UniqueQuery.build(getEntityPath(), field, value, scope, params, id));
        return ResponseEntity.ok(Map.of("unique", !taken));
    }

    protected Optional<E> processPost(final P dto) {
        final Optional<E> newEntOptional = converter.fromDtoP(dto, Optional.empty());
        E newEnt = null;

        if (newEntOptional.isPresent())
            newEnt = executeEventInsert(newEntOptional.get());
        return Optional.ofNullable(newEnt);
    }

    /**
     * Cache de GET por id ({@code getObject}), atualizado em toda escrita (create/update) e
     * invalidado em toda remocao - nao cobre {@code getObjectList} (paginacao/filtro geram
     * espaco de chaves grande demais pra valer a pena). Nome do cache Redis = nome simples da
     * entidade (ex. {@code User}); chave = {@code clientId:id} pra entidades {@link ClientBaseId}
     * (garante que um cache hit nunca vaze dado de um cliente pra outro - o filtro Hibernate de
     * multi-tenant so age em cima de query, nao de cache), ou so {@code id} pras entidades de
     * catalogo sem cliente. Sem {@code CacheManager} configurado, ou sem cliente resolvido pra
     * uma entidade {@link ClientBaseId}, o cache e simplesmente ignorado (sempre vai ao banco).
     *
     * <p>Um cache hit em {@code getObject} devolve a resposta direto, sem passar por
     * {@code getValidSelectedObject()}: por isso o controller que o define nao le nem preenche o cache
     * no {@code getObject}. Um controller cuja resposta depende de quem pede (sem esse hook) desliga o
     * cache com {@link #disableCache()}.
     */
    @Override
    public void disableCache() {
        cacheDisabled = true;
    }

    private Cache getCache() {
        if (cacheDisabled)
            return null;
        final CacheManager cacheManager = CacheHolder.getCacheManager();
        return cacheManager != null ? cacheManager.getCache(getEntityPath().getType().getSimpleName()) : null;
    }

    private boolean isClientScoped() {
        return ClientBaseId.class.isAssignableFrom(getEntityPath().getType());
    }

    private boolean cacheable(final Cache cache) {
        return cache != null && (!isClientScoped() || SecurityUtils.getLoggedClientId() != null);
    }

    private String cacheKey(final I id, final Long clientId) {
        return EntityCache.key(getEntityPath().getType(), id, clientId);
    }

    private void cachePut(final E ent) {
        final Cache cache = getCache();
        if (!cacheable(cache))
            return;

        final Long clientId = ent instanceof final ClientBaseId clientEnt ? clientEnt.getClientId() : null;
        if (isClientScoped() && clientId == null)
            return;

        converter.toDto(ent).ifPresent(dto -> cache.put(cacheKey(ent.getId(), clientId), dto));
    }

    private void cacheEvict(final I id) {
        final Cache cache = getCache();
        if (!cacheable(cache))
            return;

        cache.evict(cacheKey(id, SecurityUtils.getLoggedClientId()));
    }

}
