package br.com.guilherme.javabase.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import br.com.guilherme.javabase.exception.BadRequestException;
import br.com.guilherme.javabase.exception.EntityNotFound;

class LocalFileStorageTest {

    @TempDir
    private Path temp;

    private Path root;
    private LocalFileStorage storage;

    @BeforeEach
    void create() throws IOException {
        root = temp.resolve("storage");
        storage = new LocalFileStorage(root.toString());
    }

    private static InputStream content(final int size) {
        return new ByteArrayInputStream(new byte[size]);
    }

    /** Arquivos que sobraram na pasta, inclusive {@code .part}. */
    private List<Path> files() throws IOException {
        try (Stream<Path> walk = Files.walk(temp)) {
            return walk.filter(Files::isRegularFile).toList();
        }
    }

    @Test
    void storesLoadsAndDeletes() throws IOException {
        final byte[] data = new byte[200 * 1024];
        data[150_000] = 7;

        final FileStorage.Stored stored = storage.store("client/1", new ByteArrayInputStream(data), data.length);

        assertTrue(stored.key().matches("client/1/[0-9a-f-]{36}"), stored.key());
        assertEquals(data.length, stored.size());
        assertArrayEquals(data, storage.load(stored.key()).getContentAsByteArray());
        assertEquals(1, files().size());

        storage.delete(stored.key());

        assertEquals(List.of(), files());
        storage.delete(stored.key());
        assertThrows(EntityNotFound.class, () -> storage.load(stored.key()));
    }

    @Test
    void eachUploadGetsItsOwnKey() {
        assertFalse(storage.store("a", content(1), 10).key().equals(storage.store("a", content(1), 10).key()));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 11 })
    void emptyOrTooBigIsRefusedAndNothingIsKept(final int size) throws IOException {
        assertThrows(BadRequestException.class, () -> storage.store("a", content(size), 10));
        assertEquals(List.of(), files());
    }

    @Test
    void interruptedUploadKeepsNothing() throws IOException {
        final InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("connection lost");
            }
        };

        assertThrows(UncheckedIOException.class, () -> storage.store("a", broken, 10));
        assertEquals(List.of(), files());
    }

    @ParameterizedTest
    @ValueSource(strings = { "..", "../outside", "a/../../outside", "../storage-sibling", "/outside" })
    void prefixCannotLeaveTheFolder(final String prefix) throws IOException {
        assertThrows(IllegalArgumentException.class, () -> storage.store(prefix, content(1), 10));
        assertEquals(List.of(), files());
    }

    @ParameterizedTest
    @ValueSource(strings = { "../secret", "a/../../secret", "../storage-sibling/secret" })
    void keyCannotReadOrDeleteOutsideTheFolder(final String key) throws IOException {
        final Path secret = Files.writeString(temp.resolve("secret"), "s");
        Files.createDirectories(temp.resolve("storage-sibling"));
        Files.writeString(temp.resolve("storage-sibling/secret"), "s");

        assertThrows(IllegalArgumentException.class, () -> storage.load(key));
        assertThrows(IllegalArgumentException.class, () -> storage.delete(key));
        assertTrue(Files.exists(secret));
        assertEquals(2, files().size());
    }

    @Test
    void absoluteKeyOutsideTheFolderIsRefused() throws IOException {
        final Path secret = Files.writeString(temp.resolve("secret"), "s");

        assertThrows(IllegalArgumentException.class, () -> storage.load(secret.toString()));
        assertThrows(IllegalArgumentException.class, () -> storage.delete(secret.toString()));
        assertTrue(Files.exists(secret));
    }

    @Test
    void folderIsNotAFile() {
        storage.store("a", content(1), 10);

        assertThrows(EntityNotFound.class, () -> storage.load("a"));
        // Pasta com conteudo nao e' apagada, e a falha so' vai para o log.
        storage.delete("a");
        assertTrue(Files.isDirectory(root.resolve("a")));
    }
}
