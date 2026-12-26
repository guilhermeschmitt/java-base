package br.com.guilherme.javabase.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.InputStream;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.Resource;

import br.com.guilherme.javabase.storage.FileStorage;
import br.com.guilherme.javabase.storage.LocalFileStorage;

class FileStorageAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(FileStorageAutoConfiguration.class));

    @TempDir
    private Path temp;

    @Test
    void noPropertyNoStorage() {
        runner.run(context -> assertEquals(0, context.getBeanNamesForType(FileStorage.class).length));
    }

    @Test
    void propertyCreatesTheLocalStorage() {
        runner.withPropertyValues("app.storage.dir=" + temp)
                .run(context -> assertInstanceOf(LocalFileStorage.class, context.getBean(FileStorage.class)));
    }

    @Test
    void ownBeanTakesPrecedence() {
        final FileStorage own = new FileStorage() {
            @Override
            public Stored store(final String prefix, final InputStream content, final long maxBytes) {
                return null;
            }

            @Override
            public Resource load(final String key) {
                return null;
            }

            @Override
            public void delete(final String key) {
            }
        };

        runner.withPropertyValues("app.storage.dir=" + temp).withBean(FileStorage.class, () -> own)
                .run(context -> assertSame(own, context.getBean(FileStorage.class)));
    }
}
