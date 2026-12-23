package br.com.guilherme.javabase.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.SecretKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Emite e valida os JWT de acesso e de refresh. Ambos sao assinados com a mesma chave HMAC
 * ({@code app.jwt.secret}) mas tem TTLs diferentes e claims diferentes - o token de acesso carrega
 * {@code clientId}/{@code role} (pro filtro popular {@code CurrentUserHolder} sem consultar o
 * banco a cada requisicao); o de refresh so carrega o id do usuario, porque o projeto consumidor
 * deve sempre conferir o usuario de novo no banco antes de emitir um par novo (rejeita usuario
 * inativo/removido mesmo com um refresh token ainda "valido").
 *
 * <p>A claim {@code tokenType} diz para que o token serve: o filtro so' autentica um de acesso
 * ({@link #isAccessToken}) e a renovacao so' aceita um de refresh ({@link #parseRefreshToken}). Token sem a
 * claim (emitido antes dela) nao vale para nenhum dos dois.
 *
 * <p>Generico de proposito - nao conhece a entidade {@code User} (ou equivalente) do projeto
 * consumidor, so' os dados primitivos necessarios pro token.
 */
public class JwtService {

    private static final String CLAIM_CLIENT_ID = "clientId";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_TOKEN_TYPE = "tokenType";
    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_REFRESH = "refresh";
    // Opcionais, emitidos pelo java-test (extraClaims): departamento da pessoa e os que ela gere.
    private static final String CLAIM_DEPARTMENT_ID = "departmentId";
    private static final String CLAIM_MANAGED_DEPARTMENTS = "managedDepartments";

    private final SecretKey key;
    private final JwtProperties properties;

    public JwtService(final JwtProperties properties) {
        this.key = Keys.hmacShaKeyFor(requireSecret(properties.getSecret()).getBytes(StandardCharsets.UTF_8));
        this.properties = properties;
    }

    /**
     * Sem {@code JWT_SECRET} o servico nao sobe. Quando a variavel nao existe, o binder deixa o texto literal do
     * {@code application.yml} na propriedade, por isso ele tambem conta como ausente.
     */
    private static String requireSecret(final String secret) {
        if (secret == null || secret.isBlank() || "${JWT_SECRET}".equals(secret))
            throw new IllegalStateException("JWT_SECRET ausente: defina a variável de ambiente JWT_SECRET "
                    + "(propriedade app.jwt.secret), com no mínimo 32 bytes e o mesmo valor em todos os serviços.");
        return secret;
    }

    public GeneratedToken generateAccessToken(final Long userId, final Long clientId, final String role) {
        return generateAccessToken(userId, clientId, role, Map.of());
    }

    /**
     * Mesmo access token, com claims extras do projeto consumidor (ex.: os produtos que o usuario acessa, no
     * java-test). Nao sobrescrevem as do proprio token (sub/jti/clientId/role/tokenType/iat/exp) - essas sao aplicadas
     * depois. Ficam no payload, que qualquer um le (base64): nada sigiloso aqui, e o tamanho do token cresce com
     * elas.
     */
    public GeneratedToken generateAccessToken(final Long userId, final Long clientId, final String role,
            final Map<String, ?> extraClaims) {
        final Instant now = Instant.now();
        final Instant expiresAt = now.plus(properties.getAccessTokenTtl());
        final String jti = UUID.randomUUID().toString();

        final String token = Jwts.builder()
                .claims(extraClaims == null ? Map.of() : extraClaims)
                .id(jti)
                .subject(String.valueOf(userId))
                .claim(CLAIM_CLIENT_ID, clientId)
                .claim(CLAIM_ROLE, role)
                .claim(CLAIM_TOKEN_TYPE, TYPE_ACCESS)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();

        return new GeneratedToken(token, jti, expiresAt);
    }

    public GeneratedToken generateRefreshToken(final Long userId) {
        final Instant now = Instant.now();
        final Instant expiresAt = now.plus(properties.getRefreshTokenTtl());
        final String jti = UUID.randomUUID().toString();

        final String token = Jwts.builder()
                .id(jti)
                .subject(String.valueOf(userId))
                .claim(CLAIM_TOKEN_TYPE, TYPE_REFRESH)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();

        return new GeneratedToken(token, jti, expiresAt);
    }

    /**
     * @throws io.jsonwebtoken.JwtException se a assinatura nao bater, ou o token estiver
     *                                       malformado/expirado - quem chama deve tratar como
     *                                       "token invalido", sem detalhar o motivo pro cliente.
     */
    public Claims parseAndValidate(final String token) {
        final Jws<Claims> jws = Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
        return jws.getPayload();
    }

    /** Como {@link #parseAndValidate}, recusando o que nao for um refresh token. */
    public Claims parseRefreshToken(final String token) {
        final Claims claims = parseAndValidate(token);
        if (!TYPE_REFRESH.equals(claims.get(CLAIM_TOKEN_TYPE)))
            throw new JwtException("Not a refresh token");
        return claims;
    }

    public boolean isAccessToken(final Claims claims) {
        return TYPE_ACCESS.equals(claims.get(CLAIM_TOKEN_TYPE));
    }

    /**
     * Le como {@code Number} e converte, em vez de {@code claims.get(key, Long.class)}: o JSON
     * nao distingue Integer de Long, entao valores pequenos de clientId podem desserializar como
     * Integer e um cast direto pra Long quebraria.
     */
    public Long getClientId(final Claims claims) {
        final Object value = claims.get(CLAIM_CLIENT_ID);
        return value instanceof final Number number ? number.longValue() : null;
    }

    public String getRole(final Claims claims) {
        return claims.get(CLAIM_ROLE, String.class);
    }

    /** Claim opcional {@code departmentId} (departamento da pessoa), null quando nao vem. */
    public Long getDepartmentId(final Claims claims) {
        final Object value = claims.get(CLAIM_DEPARTMENT_ID);
        return value instanceof final Number number ? number.longValue() : null;
    }

    /** Claim opcional {@code managedDepartments} (ids dos departamentos que a pessoa gere), vazio quando nao vem. */
    public List<Long> getManagedDepartmentIds(final Claims claims) {
        final Object value = claims.get(CLAIM_MANAGED_DEPARTMENTS);
        if (!(value instanceof final Collection<?> ids))
            return List.of();
        return ids.stream().filter(Number.class::isInstance).map(id -> ((Number) id).longValue()).toList();
    }

    public record GeneratedToken(String token, String jti, Instant expiresAt) {
    }
}
