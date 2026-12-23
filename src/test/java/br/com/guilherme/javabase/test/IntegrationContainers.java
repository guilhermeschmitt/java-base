package br.com.guilherme.javabase.test;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * PostgreSQL, Redis e RabbitMQ dos testes de integracao, nas versoes da stack. Um container de cada por JVM de
 * teste, ligado so' quando a propriedade dele e' lida (um projeto sem RabbitMQ nao o sobe) e derrubado pelo
 * Testcontainers no fim. Nao sao beans de proposito: parar junto com um contexto derrubaria os outros em cache.
 */
public final class IntegrationContainers {

    private IntegrationContainers() {
    }

    public static void register(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> Postgres.INSTANCE.getJdbcUrl());
        registry.add("spring.datasource.username", () -> Postgres.INSTANCE.getUsername());
        registry.add("spring.datasource.password", () -> Postgres.INSTANCE.getPassword());

        registry.add("spring.data.redis.host", () -> Redis.INSTANCE.getHost());
        registry.add("spring.data.redis.port", () -> Redis.INSTANCE.getMappedPort(Redis.PORT));

        registry.add("spring.rabbitmq.host", () -> Rabbit.INSTANCE.getHost());
        registry.add("spring.rabbitmq.port", () -> Rabbit.INSTANCE.getAmqpPort());
        registry.add("spring.rabbitmq.username", () -> Rabbit.INSTANCE.getAdminUsername());
        registry.add("spring.rabbitmq.password", () -> Rabbit.INSTANCE.getAdminPassword());
    }

    private static final class Postgres {
        static final PostgreSQLContainer INSTANCE = new PostgreSQLContainer("postgres:17");
        static {
            INSTANCE.start();
        }
    }

    private static final class Redis {
        static final int PORT = 6379;
        static final GenericContainer<?> INSTANCE = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                .withExposedPorts(PORT);
        static {
            INSTANCE.start();
        }
    }

    private static final class Rabbit {
        static final RabbitMQContainer INSTANCE = new RabbitMQContainer(
                DockerImageName.parse("rabbitmq:4-management-alpine"));
        static {
            INSTANCE.start();
        }
    }
}
