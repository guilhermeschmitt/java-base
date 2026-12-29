# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

`java-base` is a shared Spring Boot **library** (packaged as a plain `.jar`, not an executable app) that provides a generic CRUD framework — base entities, DTOs, controllers, services, converters, validators, exception handling and RSQL-style filtering — reused by consumer projects such as `java-test` (sibling repo, same parent directory). It does not run on its own; it is installed to the local `.m2` repo and consumed as a Maven dependency.

It intentionally does **not** extend `spring-boot-starter-parent` (that's for executable apps); versions are managed by importing the `spring-boot-dependencies` BOM instead.

## Commands

```bash
mvn -o clean install -DskipTests   # build and install to local .m2 for java-test to consume
mvn -o clean package                # compile + run tests (Docker ligado)
mvn -o test -Dtest=ClassName#methodName   # run a single test
```

Use `-o` (offline) once dependencies are already resolved locally — this has been the working pattern in this environment. Veja [Testes](#testes).

After changing anything in `java-base`, **`mvn -o clean install -DskipTests` must be re-run** so `java-test`'s Docker build (which builds `java-base` from source in its own multi-stage Dockerfile) and any local Maven build of `java-test` pick up the change.

QueryDSL Q-classes and Lombok are both annotation-processor generated at compile time (see `maven-compiler-plugin` config in `pom.xml`); a clean build regenerates them into `target/generated-sources`.

## Testes

O CI (`.github/workflows/ci.yml`) roda `mvn clean install` em `push` e `pull_request`. O CI dos serviços faz checkout deste repositório.

JUnit 5, Surefire padrão: classes `*Test` (o sufixo `IT` não é executado). `mvn clean install` roda tudo e exige o Docker ligado; `-DskipTests` ainda compila os testes e gera o test-jar (o Dockerfile dos serviços passa por aí), `-Dmaven.test.skip=true` não gera e quebra o build de teste dos consumidores.

- Unitário: sem Spring e sem container (ex.: `security/DepartmentScopeTest`, `criteria/BooleanBuilderParseTest`, `storage/FileTypesTest`, `storage/LocalFileStorageTest`).
- Teste com `@Disabled("Defeito: ...")` documenta um defeito conhecido: a correção começa reativando o teste.
- Integração web: estende `test/IntegrationTest` (ex.: `web/JwtSecurityWebTest`, sobre a aplicação mínima `web/TestApplication`). Há um teste por assunto: `AuthenticationWebTest`, `TenantIsolationWebTest`, `GenericCrudWebTest`, `SearchOperatorsWebTest`, `SearchMatrixWebTest` (cada operador em cada tipo de campo), `SearchableFieldsWebTest`, `NestedCollectionSearchWebTest` (List e Set aninhados, sobre `Depot`); `Product` é a entidade completa (validator, papéis, `/unique`). Os testes da própria biblioteca usam `spring.cache.type=simple`.

### Suporte publicado para os consumidores (test-jar)

O test-jar leva só o pacote `br.com.guilherme.javabase.test`:

- `IntegrationTest`: `@SpringBootTest` + MockMvc (com os filtros de segurança e de cliente), containers, segredo JWT de teste e `app.storage.dir` em `target/`. Oferece `token(userId, clientId, role[, claims])`, `doGet`/`doPost`/`doPut`/`doDelete(token, url, ...)` (token null = anônimo) e `body(result)` (JSON).
- `IntegrationContainers`: PostgreSQL 17, Redis 7 e RabbitMQ 4, um por JVM, cada um ligado só se a aplicação ler a propriedade dele.

O banco é compartilhado por toda a execução e não é limpo: cada teste cria dados com valores únicos.

Escopo `test` não é transitivo; o `pom.xml` do consumidor declara (versões vêm do `spring-boot-starter-parent`, menos a da `java-base`), além do `spring-boot-starter-test`:

```xml
<dependency>
    <groupId>br.com.guilherme</groupId>
    <artifactId>java-base</artifactId>
    <version>${java-base.version}</version>
    <type>test-jar</type>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-webmvc-test</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>testcontainers-postgresql</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>testcontainers-rabbitmq</artifactId>
    <scope>test</scope>
</dependency>
```

A aplicação precisa ter ao menos uma entidade `ClientBaseId`; sem nenhuma, o filtro `clientFilter` não existe e toda requisição com cliente logado responde 500.

## Architecture

### The generic CRUD stack

Every consumer entity flows through the same layered, generic pipeline. For an entity `X`, a consumer project wires up:

`XController extends BaseControllerImpl` → `BaseControllerDispatcherImpl` (internal, constructed by `BaseControllerImpl`) → `XServiceImpl extends BaseServiceImpl` → `XRepository extends BaseRepository` (QueryDSL-enabled Spring Data repo), with `XConverter extends BaseConverterDtoImpl` handling entity↔DTO mapping and an optional `XDtoValidator implements DtoValidator` for business-rule validation on create/update.

Generic type parameters follow this shape everywhere: `<D (full response dto), U (update dto), P (create dto), E (entity), I (id type), B (basic/list-view dto)>`. Getting these in the wrong order is the most common mistake when wiring a new entity.

**Consumer projects use only `XServiceImpl` directly — never create a separate `XService` interface** unless a narrower contract is genuinely needed. `BaseServiceImpl` already implements `BaseService`; adding a per-entity interface on top is pure ceremony this codebase deliberately avoids.

`BaseControllerImpl` provides the five standard REST endpoints (`GET /{id}`, `GET` list, `POST`, `PUT /{id}`, `DELETE /{id}`) for free. Individual endpoints can be disabled per-controller via `getBloquedMethodsCore()`. A sixth, `GET /unique?field=&value=[&id=][&<scope>=...]` → `{ "unique": bool }`, is opt-in: it answers 501 unless the controller declares a whitelist in its constructor via `getUniqueRules().put("<field>", Map.of("<query param>", "<entity path>"))` (e.g. `Map.of("typeService", "typeService.id")`; `Map.of()` = unique in the whole tenant). Every scope param is required, `id` excludes the record itself, values are converted to the attribute types by reflection (`UniqueQuery`), and the check — like every other endpoint, delegated to the dispatcher (`BaseControllerDispatcher.checkUnique`) — uses `BaseService.existsByPredicate` (tenant filter applies, inactive rows count). It is a form convenience (the vue-base yup `.unique()`), so the save must still validate on its own; access is the same as `GETALL`. Hooks for custom behavior around persistence live on `BaseServiceImpl` (`beforeSave`, `afterSave`, `beforeDelete`, `afterDelete`, `saveChildRecords`, `removeChildRecords`) and on the dispatcher (`addEvent(DBEventType.BEFORE_INSERT/AFTER_INSERT/BEFORE_UPDATE/AFTER_UPDATE, ...)`). `GET /{id}` is cached in Redis when the consumer has a `CacheManager` (cache = entity simple name, key `clientId:id`, refreshed on every write of the generic CRUD, evicted on delete and, through the entity's `@PostUpdate`, after the commit of any other update; a bulk `@Modifying` query skips it and calls `EntityCache.evictAfterCommit`); a controller whose response depends on who asks (a per-user `canEdit`, visibility narrower than the client) calls `getDispatcher().disableCache()` in its constructor, since a cache hit skips the service.

Read scope per user: `getDispatcher().setCurrentFilter(...)` restricts the listing and `?listaID=`; `setValidSelectedObject(...)` restricts `GET /{id}` (204 when refused; it skips the cache read) and `?listaID=`. `PUT` and `DELETE` apply both (204, nothing written). `GET /{id}` does **not** apply `currentFilter` and the listing does not apply `validSelectedObject`: a controller that restricts by user declares both. Own endpoints outside the generic CRUD check the scope themselves.

### Soft delete is baked into the base, not opt-in

`SimpleBaseId` (the base `@MappedSuperclass` for `id`) carries an `active` boolean defaulting to `true`. `BaseServiceImpl.deleteById` never issues a hard delete — it sets `active = false` and saves. `BaseDispatcherImpl.verifyCurrentFilter` automatically ANDs `active==true` into every **list** query predicate, so soft-deleted rows silently disappear from `GET` list/search results — **unless** the `search` itself has a criterion on the top-level `active` selector (`BooleanBuilderParse.referencesField`), in which case that criterion wins (e.g. `active==false` lists only the inactive rows; this is what the front-end "Situation" filters send). `GET /{id}` is **not** filtered this way — fetching a soft-deleted record by id still works. Any new entity inheriting `SimpleBaseId`/`ClientBaseId` gets this behavior automatically; there is nothing to configure.

### Multi-tenant entities: `ClientBaseId`

`ClientBaseId extends SimpleBaseId` adds a raw `client_id` `Long` column for entities scoped to a tenant. It is deliberately **not** a `@ManyToOne` — `java-base` cannot depend on a consumer project's `Client` entity. A consumer project that wants a navigable `@ManyToOne` to its own `Client` entity declares that field itself instead of using this class. For `ClientBaseId` entities the library enforces tenant isolation: `ClientFilterInterceptor` enables a Hibernate filter on each request with a logged-in client, restricting every `SELECT` (including load by id) to that client (this relies on `spring.jpa.open-in-view=true`), and `BaseServiceImpl.verifyClientOwnership` rejects an insert/update whose `clientId` differs. With no client resolved for the request, neither restriction applies. The consumer still verifies, typically in the entity's `XDtoValidator`, that records referenced by id belong to the caller's client.

### Auditing

`SimpleAuditory<I>` (extended by `SimpleBaseId`) auto-populates `createdBy`/`createdAt`/`updatedBy`/`updatedAt` via `@PrePersist`/`@PreUpdate` JPA callbacks, reading the acting user id from `SecurityUtils.getLoggedUserId()` which `SecurityAutoConfiguration` wires to `CurrentUserHolder` when Spring Security is on the classpath. With no authenticated user the id is `null` (`0L` only if the lookup throws).

### RSQL-style filtering (`?search=`)

List endpoints accept a `search` query param parsed by `BooleanBuilderParse`/`ProcessFilter` (using `cz.jirutka.rsql:rsql-parser`) into a QueryDSL `BooleanBuilder` against the entity's generated `Q`-class. Supported operators are defined in `SearchOperation` (`==`, `!=`, `>=`, `>`, `<=`, `<`, `=lk=`, `=ctn=`, `=in=`, `=nin=`, `=bt=`, `=sw=`, `=ew=`), and nested-property paths (e.g. `client.id==3`) are supported via dot notation. A path may cross relationships, `List` and `Set` in any order and depth (`items.parts.label`); each collection becomes an `any()` of its elements. Each criterion is its own `exists`, so two criteria on the same collection may match different elements, and a record is never repeated. On a collection, `!=` on text means "no element is equal" (empty collections included), while `=nin=` (any type) and `!=` on other types mean "some element differs". Between the first and last double quote of a value, quotes and backslashes are literal, so the client sends the text unescaped (a value that mixes a quote with an operator symbol is still rejected). In the lists of `=in=`, `=nin=` and `=bt=` the same applies to each quoted item: the closing quote is the one followed by `,` or the last one of the list (so only a value containing `",` cannot be sent). An unquoted item cannot contain a comma. The `active==true` filter described above is injected through this same parser. A criterion is never silently dropped: the answer is 400 (`ERR_INVALID_FILTER`) for an operator the field type does not support, a relationship or collection compared directly (`owner==1`; use `owner.id`), a value that does not convert to a number or date/time (a boolean reads anything but `true` as false), `null` in `>`, `>=`, `<`, `<=`, `=bt=` with a single value on a non-numeric field, and `=bt=` with more than two values. Supported per type:

| Type | Operators |
|---|---|
| text | all but `=bt=` |
| number, date, time, date-time | `==`, `!=`, `>`, `>=`, `<`, `<=`, `=bt=`, `=in=`, `=nin=` |
| boolean, enum | `==`, `!=`, `=in=`, `=nin=` |

`==null` / `!=null` test for absence on number, boolean, date, time and date-time (on text they compare with the word "null").

On a date-time field a value without time (`d`, no `T`) means the whole day, decided value by value (a value with time is exact): `>=d` from `d` 00:00; `>d` from `d+1` 00:00; `<d` before `d` 00:00; `<=d` before `d+1` 00:00; `==d` / `!=d` inside / outside the day; `=bt=(a,b)` from `a` 00:00 to before `b+1` 00:00; `=in=` / `=nin=` inside / outside any of the days.

An `Instant` field accepts a value with offset or `Z`; without them (and for whole days) the server time zone applies. A `LocalDateTime` field does not accept offset (400). Numbers are converted for `BigDecimal`, `Long`, `Integer`, `Double`, `Float` and `Short`; another numeric type answers 400.

### Campos pesquisáveis e ordenáveis (`criteria/Searchable`)

A entidade declara os campos aceitos em `?search=` e `?sort=`; o resto responde 400 (`ERR_FIELD_NOT_ALLOWED`):

```java
@Entity
@Searchable({ "name", "email", "type", "department.id", "department.name" })
public class User extends ClientBaseId { ... }
```

- Uma lista só, para filtro e ordenação. O nome é o que o cliente envia, igual caractere a caractere.
- `id` e `active` (do nível da entidade) valem sempre: não precisam ser listados. Cobrem o `sort=id` padrão, o `active==true` injetado e o filtro "Situation".
- Caminho em relacionamento ou coleção vai inteiro (`client.id`, `planProducts.product.name`); listar `client` não libera `client.id`. `clientId` também precisa ser listado, se a tela usar.
- Todo campo usado pela tela em filtro, coluna ordenável, autocomplete ou `@PageableDefault(sort = ...)` tem que estar na lista.
- Qualquer seletor com `password` no nome, em qualquer trecho do caminho, é recusado mesmo que listado.
- **Fechado por padrão:** entidade sem a anotação só aceita `id` e `active`. Entidade nova com tela de lista precisa declarar os campos.
- Não vale para o `GET /unique`, que tem a própria lista (`getUniqueRules()`), nem para `?listaID=`.
- Quem aplica é o CRUD genérico. Endpoint próprio que receba `Pageable` do cliente chama `SearchableFields.checkSort(Entidade.class, page)` (`BooleanBuilderParse.parse` já confere o filtro).

### Exception handling

`GlobalExceptionHandler` (a `@RestControllerAdvice`) is registered automatically in any consumer app via `WebExceptionHandlingAutoConfiguration` (Spring Boot auto-configuration, listed in `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` — a consumer's own component-scan never reaches `br.com.guilherme.javabase` on its own, hence the explicit auto-configuration classes for `GlobalExceptionHandler` and `ExceptionDatabaseImpl`). It handles: any `BusinessException` subclass (status taken from `httpStatus()`), `MethodArgumentNotValidException` (Bean Validation failures → 400 with field-level messages), `MethodArgumentTypeMismatchException`/`MissingServletRequestParameterException` (a path/query param that doesn't convert — e.g. a value outside an enum — or a missing required one → 400, not 500), `AsyncRequestNotUsableException`/`AsyncRequestTimeoutException` (an async response - e.g. a Server-Sent Events stream - whose client left or timed out: 503 with no body, since the stream's `text/event-stream` Content-Type cannot carry the JSON `ErrorResponse`), `HttpMessageNotReadableException` (400), `DataIntegrityViolationException` thrown at commit (an update that duplicates a unique value only fails there → 400; as on insert, the database detail goes to the log, never to the response) and `PropertyReferenceException` (`?sort=` with a field the entity does not have → 400). Exceptions of Spring MVC itself (`org.springframework.web.ErrorResponse`: unknown route, method or Content-Type not accepted, `ResponseStatusException`) keep their 4xx status. Anything else is unexpected: it is logged (`ERROR`, with the full stack trace) and answered as 500 with a generic message (`ERR_UNEXPECTED`), never the internal one - so don't throw a plain exception to tell the user something; use a `BusinessException`.

Domain-level exceptions extend `BusinessException` (`BadRequestException`, `ConflictException` (409 with a detail - the record changed state and the operation no longer applies, e.g. someone else took a task first; `UpdateError` stays for JPA version conflicts), `EntityNotFound`, `UnauthorizedException`, `UpdateError`, etc.) and take an `ErrorSeverity` + `EnumErrorMessage` (+ optional extra args). `ExceptionDatabaseImpl.translateMessageDatabase` converts low-level JPA/DB exceptions (`DataIntegrityViolationException`, `OptimisticLockingFailureException`) into these domain exceptions inside `BaseServiceImpl`'s insert/update/delete paths, so callers of the service layer only ever see business exceptions.

### Error message i18n

`EnumErrorMessage` resolves messages from `error-messages.properties` (English, default) using the current request's `Locale` via `LocaleContextHolder`. A `pt_BR` translation already exists (`error-messages_pt_BR.properties`); add further locales the same way. Deliberately uses `ResourceBundle.Control.getNoFallbackControl` so an unmapped locale falls back to the bundle's own default (English) rather than the JVM's default locale — otherwise a JVM running with a pt_BR system locale would silently return Portuguese messages to every request regardless of the request's actual `Accept-Language`.

### Tipo do token (`security/JwtService`)

O segredo (`app.jwt.secret` = `${JWT_SECRET}`, sem valor padrão nos serviços) é obrigatório: nulo, vazio ou o texto literal `${JWT_SECRET}` derruba a inicialização com a mensagem "JWT_SECRET ausente".

Os JWT levam a claim `tokenType` (`access` ou `refresh`). O `JwtAuthenticationFilter` só autentica token de acesso com `role`; o resto vira 401. Quem renova usa `JwtService.parseRefreshToken` (recusa token de acesso); `parseAndValidate` só confere assinatura e validade. Token sem a claim não vale.

### Link de senha (`security/PasswordResetTokenService`)

`generate(userId)` usa `app.jwt.password-reset-ttl`; `generate(userId, Duration ttl)` define a validade (link de boas-vindas). O consumidor usa só `consume`, que lê e apaga o token numa operação (`GETDEL`) e devolve o usuário: de chamadas simultâneas, só uma passa (se a transação falhar depois, a pessoa pede outro link). `resolve` só consulta. Um token novo invalida os anteriores do mesmo usuário.

### Permissões por perfil (`security/`)

A claim `permissions` do access token leva as permissões de API em forma curta, uma letra por verbo e uma entrada por recurso, `{ "USER": "CRUD", "DEPARTMENT": "O" }` (`O` = `READ_..._OPTIONS`; `ApiPermissions.group`; o emissor é o java-test) e o `JwtAuthenticationFilter` as transforma em authorities (`READ_USER`, `READ_DEPARTMENT_OPTIONS`). `ProfileRoles`: `CLIENT_ADMIN` e `CLIENT_USER` são limitados por elas; `ADMIN` e `USER` seguem só o papel.

- **CRUD genérico** (`PermissionAccessGuard`, o `AccessGuard` padrão): o controller sobrescreve `getResourceCode()` (ex.: `"USER"`) e os papéis limitados passam a precisar de `READ_`/`CREATE_`/`UPDATE_`/`DELETE_<recurso>`, **além** da regra de `getAllowedRolesCore()`. Sem `getResourceCode()`, só o papel. O mesmo vale para quem chama `accessGuard.checkAccess` à mão: só um recurso em maiúsculas (`FLOW_SETTINGS`) exige permissão; um rótulo como `"service-desk"` segue só o papel.
- **Endpoint próprio**: `@PreAuthorize("@permissions.has('READ_X_OPTIONS')")`; outros papéis só passam se informados (`has('READ_X_OPTIONS', 'USER')`). Não usar `hasAuthority` direto, que barra os papéis sem permissões no token. A recusa vira 403 (`AccessDeniedAdvice`).

### Produto contratado (`security/ProductAccess`)

Serviço de produto recusa quem não tem o produto. Desligado por padrão: o bean só existe com `app.security.product-code` (ex.: `FLW`; vazio derruba a inicialização), e é o `SecurityConfig` do consumidor que o liga, depois das rotas públicas: `.anyRequest().access(productAccess)`. Vale assim para todo endpoint autenticado (SSE incluído), com ou sem regra de papel ou permissão: sem token, 401; sem o produto na claim `products` (`[{ "code": "FLW" }]`, emitida pelo java-test; o `JwtAuthenticationFilter` a deixa na requisição), 403; o `ADMIN` global passa sem a claim. Serviço sem a propriedade (java-test, java-notification) segue com `.authenticated()`. Teste: `web/ProductAccessWebTest`.

### Department scope (`security/DepartmentScope`)

`JwtAuthenticationFilter` also reads the optional claims `departmentId` and `managedDepartments` (emitted by java-test) into `CurrentUserHolder` (`getDepartmentId()`, `getManagedDepartmentIds()`). `DepartmentScope` answers the manager questions every service asks: `managesAll()` (role `CLIENT_ADMIN`), `isManager()` (all or at least one department), `manages(departmentId)`, `managesAny(ids)`, `managedDepartmentIds()`. Who belongs to which department each service knows from its own user replica. Values last until the next token refresh.

### Health e documentação da API

`spring-boot-starter-actuator` e springdoc-openapi (`springdoc-openapi-starter-webmvc-ui`) chegam transitivamente. Os padrões vêm de `config/ObservabilityDefaultsPostProcessor` (registrado em `META-INF/spring.factories`, porque o `application.yml` de uma biblioteca não vale para o consumidor), com a menor prioridade: o projeto pode sobrescrever.

- Actuator: só `health`, sem detalhes, com `/actuator/health/liveness` e `/readiness`. O health inclui os indicadores das dependências do serviço (banco, Redis, RabbitMQ, SMTP): uma fora deixa `/actuator/health` em 503.
- Documentação (`/v3/api-docs`, `/swagger-ui.html`): desligada; ligada com a variável `API_DOCS_ENABLED=true` (no docker, repassada no `environment` do compose).
- Cada `SecurityConfig` libera as rotas, só para GET: `.requestMatchers(HttpMethod.GET, PublicPaths.GET).permitAll()` (`security/PublicPaths`), antes do `anyRequest()`.
- A compilação usa `-parameters`; num consumidor com `spring-boot-starter-parent` isso já é o padrão. `Pageable` aparece como `page`/`size`/`sort` (`springdoc.default-flat-param-object`).

### File storage (`storage/`)

Uploaded files (java-flow service attachments, java-front-desk panel media) go through `FileStorage`. The database of the consumer keeps only the metadata and the key returned by `store`.

- `store(prefix, stream, maxBytes)` streams the content (never fully in memory) under the key `<prefix>/<uuid>`. Empty, or over `maxBytes`, is a 400 and nothing is kept.
- `load(key)` returns a `Resource` to stream in the response; `delete(key)` does not fail if the file is already gone.
- `LocalFileStorage` writes to a directory and moves a `.part` file into place only when complete. The original name never becomes a path.
- `FileStorageAutoConfiguration` creates it when the consumer sets `app.storage.dir` (in docker, a volume owned by the app user). Without the property there is no storage bean; a consumer's own `FileStorage` bean (e.g. S3/MinIO) takes precedence.
- `FileTypes.detect(bufferedStream, allowed)` detects the type from the first bytes (PDF, PNG, JPEG, GIF, WebP, MP4, WebM, and the Office DOCX/XLSX/PPTX - a ZIP whose entries live under `word/`, `xl/` or `ppt/`, read from the first 64KB only when an Office type is allowed) without consuming the stream. MP4/MOV needs a video major brand in the `ftyp` box (AVIF, HEIC, M4A and 3GP are not recognized). Each consumer passes the types it accepts; the browser's Content-Type is never trusted. `FileTypes.cleanName(raw, contentType)` gives the name to show/download: no path or control chars, at most 255 chars, and an extension that matches the detected type (added when missing).
- Consumers delete stored files after commit (and the new file on rollback). That is their transaction logic, not the storage's.

### Relatórios (`report/`)

Gerador de relatórios sobre um **catálogo declarado no código** do projeto; nada é descoberto por reflexão e o usuário não manda SQL, só chaves do catálogo, operadores de lista fechada e valores (sempre parâmetros). Sem um bean `ReportCatalog`, nada é criado (`config/ReportAutoConfiguration`). Contrato da API: `../../tarefas/87-94-contrato-api.md` (filtro pelo resultado: `110-113-contrato-api.md`).

**Para ligar num projeto:**

1. Um bean `ReportCatalog(List<ReportSubject>, List<StandardReport>)`. Catálogo ou relatório padrão com erro derruba a inicialização.
2. As tabelas, numa migração (a biblioteca não tem nenhuma):

```sql
CREATE TABLE saved_reports (
    id          BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    client_id   BIGINT       NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by  BIGINT,
    created_at  TIMESTAMP    NOT NULL,
    updated_by  BIGINT,
    updated_at  TIMESTAMP,
    owner_id    BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(500) NOT NULL,
    definition  TEXT         NOT NULL,
    visibility  VARCHAR(10)  NOT NULL
);
CREATE INDEX idx_saved_reports_client ON saved_reports (client_id) WHERE active;

CREATE TABLE report_shares (
    report_id BIGINT NOT NULL REFERENCES saved_reports (id),
    user_id   BIGINT NOT NULL,
    PRIMARY KEY (report_id, user_id)
);
```

   O nome `saved_reports` é o do `@Table` da entidade; `report_shares` e as colunas são fixos.

3. Quatro classes e um diretório de pessoas:

```java
@Entity @Table(name = "saved_reports")
public class SavedReport extends BaseSavedReport { }

public interface SavedReportRepository extends BaseSavedReportRepository<SavedReport> { }

@Service
public class SavedReportServiceImpl extends BaseSavedReportService<SavedReport> {
    public SavedReportServiceImpl(ReportCatalog catalog, SavedReportRepository repository,
            ReportUserDirectory directory, ObjectMapper objectMapper) {       // tools.jackson.databind
        super(catalog, repository, directory, objectMapper);
    }
    @Override protected SavedReport newReport() { return new SavedReport(); }
}
```

   `ReportUserDirectory` (um `@Component` do projeto, sobre a réplica de usuários, **filtrando o `clientId` à mão**): `staff(clientId)` = equipe ativa (`CLIENT_ADMIN`/`CLIENT_USER`), para `share-options` e para validar `sharedWith`; `names(clientId, ids)` = `ownerName`.

4. O controller: `@RestController @RequestMapping("/api/v1/reports") class ReportController extends BaseReportController`, com `super(reportService, savedReportService)` no construtor (`ReportService` é o bean da biblioteca) e `getResourceCode()` (ex.: `"FLOW_REPORTS"`). Catálogo, execução e leitura pedem `READ_<recurso>`; criar e clonar, `CREATE_`; alterar, `UPDATE_`; excluir, `DELETE_`. Só entram `CLIENT_ADMIN` e `CLIENT_USER` (`getAllowedRoles()`); sem cliente no token, 403.

**Declarar um assunto** (uma linha por registro da tabela principal):

```java
ReportSubject.builder("services", "Services", "services", "s")   // chave, rótulo, tabela, alias
    .join("service_types", "t", "s.service_type_id")              // muitos para um: LEFT JOIN t ON t.id = <fk> AND t.client_id = :clientId
    .join("auth_users", "u", "s.requester_id")
    .totals("w", "SELECT k.service_id, SUM(c.duration_seconds) AS seconds FROM clock_events c "
            + "JOIN service_tasks k ON k.id = c.task_id AND k.client_id = :clientId "
            + "WHERE c.client_id = :clientId AND c.active = TRUE GROUP BY k.service_id", "service_id", "s.id")
    .field(ReportField.enumeration("status", "Status", "s.status").options(EnumServiceStatus.class)
            .groupable().filterable())
    .field(ReportField.bool("late", "Late", "s.final_deadline < :today AND s.completed_at IS NULL")
            .groupable().filterable())
    .field(ReportField.number("workedHours", "Worked hours", "COALESCE(w.seconds, 0) / 3600.0")
            .filterable().aggregations(Aggregation.SUM, Aggregation.AVG).unit(ReportUnit.HOURS))
    .field(ReportField.dateTime("registrationDate", "Registration date", "s.registration_date")
            .groupable().filterable())
    .period("registrationDate")                                   // obrigatório, campo de data
    .visibility(user -> user.managesAll() ? "TRUE" : "s.requester_id = :userId")   // obrigatória
    .build();
```

- A tabela principal precisa de `id`, `client_id` e `active` (só entram os ativos; `includeInactive()` desliga). `join` exige `id` e `client_id` na tabela ligada e mantém os inativos (o nome de um cadastro excluído continua aparecendo). `where(sql)` acrescenta uma condição fixa.
- **Todo SQL escrito à mão** (totais, campo com subconsulta, `where`, visibilidade) precisa de `client_id = :clientId` para cada tabela depois de `FROM`/`JOIN`: o filtro automático de cliente não vale em SQL nativo. A biblioteca conta e recusa (`SqlFragments`), mas é uma rede, não dispensa o teste de isolamento. Ela não filtra `active` nas subconsultas.
- Parâmetros disponíveis nos trechos: `:clientId`, `:userId`, `:departmentId` (-1 sem departamento), `:managedDepartmentIds` (lista para `IN`, `(-1)` quando vazia), `:today` e `:now` (no fuso da aplicação), `:zone`.
- A visibilidade recebe um `ReportUser` (`managesAll` = `CLIENT_ADMIN`, `manager`, `managedDepartmentIds`, `departmentId`, `userId`).
- Campo nasce só para listagem (`columns`); `groupable()`, `filterable()` e `aggregations(...)` liberam o resto (`SUM`/`AVG` só número; `MIN`/`MAX` número e data; `COUNT(*)` vale sempre). Coluna `TIMESTAMPTZ` precisa de `zoned()`, para agrupar e filtrar no fuso da aplicação.

**Homônimos:** campo de texto cujo valor se repete em registros diferentes (pessoa, cadastro) leva `groupedBy("u.id", "u.email")` (o complemento é opcional). O agrupamento passa a ser também pelo id, e textos iguais de registros diferentes saem como `Ana (ana@x.com)` ou `Ana (#12)`; sem isso as linhas se somam. O sufixo só aparece quando há repetição no resultado. Filtro e listagem continuam pelo texto.

**Filtro pelo resultado (`having`):** condições sobre os `values` (`COUNT`, `AVG:cost`...), só com `groupBy`, no máximo 10, somadas com "E"; vira `HAVING`, antes do limite de linhas. Operadores de comparação e `BETWEEN`; compara o que aparece no resultado (`SUM`/`AVG` com 2 casas, data e hora sem fração de segundo), e `NE` inclui o grupo sem valor. O construtor de `ReportDefinition` sem `having` continua valendo.

**Regras da execução:** período obrigatório (pontas inclusivas), no máximo 5.000 linhas (`truncated`) e 30 s (`app.reports.timeout`; estourou, 400). `NE` e `NOT_IN` incluem as linhas sem valor; `CONTAINS` ignora maiúsculas; num campo data e hora, valor sem hora vale o dia inteiro. `SUM` e `AVG` saem com 2 casas; datas saem como texto ISO; data agrupada sem `granularity` é por dia. No CSV (vírgula, UTF-8 com BOM) o enum sai com o rótulo, texto que começa com `= + - @` ganha um apóstrofo, e o corte é avisado no cabeçalho `X-Report-Truncated`. `POST /run/xlsx` (`ReportXlsx`, Apache POI) entrega o mesmo em planilha, com números e datas em células tipadas, enum com o rótulo e texto sempre como texto (com `quotePrefix` no que começa como fórmula).

**Relatórios salvos:** nasce `PRIVATE`; o dono altera, compartilha (`sharedWith`) e exclui; `COMPANY` (visível a todos os `CLIENT_*` do cliente) só `CLIENT_ADMIN` ou gestor grava, e o `CLIENT_ADMIN` pode excluir um publicado alheio. Quem não enxerga recebe 404; quem enxerga e não pode, 403. Quem enxerga executa (com a própria visibilidade: compartilha-se a consulta, nunca o resultado) e clona (o clone é privado e seu). Os padrão vêm do catálogo, sem linha no banco. Exclusão lógica. Campo que saiu do catálogo aparece em `invalidFields`; executar ou gravar com ele dá 400 (clonar pode).

**Dashboards** (contrato em `../../tarefas/105-108-contrato-api.md`): quem já ligou os relatórios cria as tabelas

```sql
CREATE TABLE dashboards (
    id          BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    client_id   BIGINT       NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by  BIGINT,
    created_at  TIMESTAMP    NOT NULL,
    updated_by  BIGINT,
    updated_at  TIMESTAMP,
    owner_id    BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    visibility  VARCHAR(10)  NOT NULL
);
CREATE INDEX idx_dashboards_client ON dashboards (client_id) WHERE active;

CREATE TABLE dashboard_blocks (
    dashboard_id BIGINT       NOT NULL REFERENCES dashboards (id),
    position     INTEGER      NOT NULL,
    report_id    BIGINT,
    report_key   VARCHAR(100),
    width        VARCHAR(5)   NOT NULL,
    PRIMARY KEY (dashboard_id, position)
);
CREATE TABLE dashboard_shares (
    dashboard_id BIGINT NOT NULL REFERENCES dashboards (id),
    user_id      BIGINT NOT NULL,
    PRIMARY KEY (dashboard_id, user_id)
);
CREATE TABLE dashboard_defaults (
    dashboard_id BIGINT NOT NULL REFERENCES dashboards (id),
    user_id      BIGINT NOT NULL,
    PRIMARY KEY (dashboard_id, user_id)
);
```

e as classes `Dashboard extends BaseDashboard` (`@Table(name = "dashboards")`), `DashboardRepository extends BaseDashboardRepository<Dashboard>`, `DashboardServiceImpl extends BaseDashboardService<Dashboard>` (`super(savedReportService, repository, directory)`, `newDashboard()`) e um controller `extends BaseDashboardController` em `/api/v1/dashboards`, com o mesmo recurso de permissão dos relatórios. Listar, ler e marcar a própria padrão pedem `READ_`; criar `CREATE_`; alterar `UPDATE_`; excluir `DELETE_`. Até 12 blocos, cada um apontando para um relatório salvo (`reportId`) ou padrão (`reportKey`); a situação do bloco (`OK`, `NO_ACCESS`, `MISSING`) é de quem pede, e a execução é o `POST /reports/run` de sempre. Compartilhar e publicar seguem os relatórios (só o dono altera; o `CLIENT_ADMIN` exclui as publicadas) e não liberam os relatórios dos blocos; o dono recebe em `restrictedReports` os que nem todos enxergam. Quem publica é quem publica relatório: o produto que restringe isso nos relatórios sobrescreve `canPublish(ReportUser)` no service de dashboard.

Testes: `report/ReportDeclarationTest` e `web/report/` (assunto de exemplo sobre `Ticket`; `SavedReportWebTest` roda sobre o DDL acima, em `src/test/resources/report-tables.sql`).

### Adding a new entity in a consumer project

A `@ManyToMany` towards an entity with the client filter (`ClientBaseId`) must be a `Set`: with a `List`, Hibernate fails when updating.

Extend `SimpleBaseId` (or `ClientBaseId` for tenant-scoped data) for the entity, then create the DTOs, repository, `XServiceImpl`, `XConverter`, optional `XDtoValidator`, and `XController` following the generic type parameter order above. New/changed tables always go through a new Flyway migration in the consumer project — this library has no schema management of its own.

## Known constraint to ask about before changing

Do not add per-entity `XService` interfaces — this was an explicit, deliberate simplification decision; use `XServiceImpl` directly.
