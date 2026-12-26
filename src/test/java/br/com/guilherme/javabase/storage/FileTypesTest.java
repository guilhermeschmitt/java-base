package br.com.guilherme.javabase.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import br.com.guilherme.javabase.exception.BadRequestException;

class FileTypesTest {

    private static final Set<String> ALL = Set.of(FileTypes.PDF, FileTypes.PNG, FileTypes.JPEG, FileTypes.GIF,
            FileTypes.WEBP, FileTypes.MP4, FileTypes.WEBM, FileTypes.DOCX, FileTypes.XLSX, FileTypes.PPTX);

    private static byte[] bytes(final String latin1) {
        return latin1.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static Optional<String> detect(final byte[] content, final Set<String> allowed) {
        return FileTypes.detect(new BufferedInputStream(new ByteArrayInputStream(content)), allowed);
    }

    private static byte[] zip(final byte[] firstContent, final String... entries) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < entries.length; i++) {
                zip.putNextEntry(new ZipEntry(entries[i]));
                zip.write(i == 0 ? firstContent : bytes("x"));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    static Stream<Arguments> known() throws IOException {
        final byte[] small = bytes("<xml/>");
        return Stream.of(
                Arguments.of(bytes("%PDF-1.7\n"), FileTypes.PDF),
                Arguments.of(bytes("\u0089PNG\r\n\u001a\n0000"), FileTypes.PNG),
                Arguments.of(bytes("\u00ff\u00d8\u00ff\u00e0"), FileTypes.JPEG),
                Arguments.of(bytes("GIF87a.."), FileTypes.GIF),
                Arguments.of(bytes("GIF89a.."), FileTypes.GIF),
                Arguments.of(bytes("RIFF\0\0\0\0WEBPVP8 "), FileTypes.WEBP),
                Arguments.of(bytes("\0\0\0\u0018ftypisom\0\0\0\0"), FileTypes.MP4),
                Arguments.of(bytes("\u001aE\u00df\u00a3...."), FileTypes.WEBM),
                Arguments.of(zip(small, "[Content_Types].xml", "word/document.xml"), FileTypes.DOCX),
                Arguments.of(zip(small, "[Content_Types].xml", "xl/workbook.xml"), FileTypes.XLSX),
                Arguments.of(zip(small, "[Content_Types].xml", "ppt/presentation.xml"), FileTypes.PPTX));
    }

    @ParameterizedTest
    @MethodSource("known")
    void detectsByContentAndAcceptsOnlyWhatIsAllowed(final byte[] content, final String type) throws IOException {
        final BufferedInputStream stream = new BufferedInputStream(new ByteArrayInputStream(content), 4);

        assertEquals(Optional.of(type), FileTypes.detect(stream, ALL));
        assertArrayEquals(content, stream.readAllBytes());
        assertEquals(Optional.of(type), detect(content, Set.of(type)));
        assertEquals(Optional.empty(), detect(content, Set.of(type.equals(FileTypes.PDF) ? FileTypes.PNG
                : FileTypes.PDF)));
    }

    /** Texto, executavel, HTML, assinatura cortada e RIFF que nao e' WebP. */
    @ParameterizedTest
    @ValueSource(strings = { "hello world", "MZ\u0090\0\u0003", "<html></html>", "%PDF", "\u0089PNG", "\u00ff\u00d8",
            "RIFF\0\0\0\0WAVEfmt ", "PK\u0003\u0004" })
    void unknownContentIsRefused(final String content) {
        assertEquals(Optional.empty(), detect(bytes(content), ALL));
    }

    @Test
    void zipThatIsNotOfficeIsRefused() throws IOException {
        final byte[] content = zip(bytes("x"), "readme.txt", "docs/word/a.txt");

        assertEquals(Optional.empty(), detect(content, ALL));
        assertEquals(Optional.empty(), detect(content, Set.of(FileTypes.PDF)));
    }

    /** So' os primeiros 64KB sao lidos: a entrada que identifica o tipo precisa estar neles. */
    @Test
    void officeEntryBeyondTheScannedSizeIsNotFound() throws IOException {
        final byte[] big = new byte[80 * 1024];
        new Random(1).nextBytes(big);
        final byte[] content = zip(big, "docProps/thumbnail.jpeg", "word/document.xml");

        assertEquals(Optional.empty(), detect(content, ALL));
    }

    @Test
    void emptyContentIsABadRequest() {
        assertThrows(BadRequestException.class, () -> detect(new byte[0], ALL));
    }

    @Test
    void readFailureIsNotHidden() {
        final InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("boom");
            }
        };

        assertThrows(UncheckedIOException.class, () -> FileTypes.detect(new BufferedInputStream(broken), ALL));
    }

    @ParameterizedTest
    @ValueSource(strings = { "avif", "avis", "heic", "heix", "mif1", "M4A ", "M4B ", "crx ", "3gp4", "\0\0\0\0" })
    void otherIsoMediaIsNotAVideo(final String brand) {
        assertEquals(Optional.empty(), detect(bytes("\0\0\0\u0018ftyp" + brand + "\0\0\0\0"), Set.of(FileTypes.MP4)));
    }

    @ParameterizedTest
    @ValueSource(strings = { "isom", "iso2", "iso4", "iso5", "iso6", "mp41", "mp42", "avc1", "dash", "M4V ", "MSNV",
            "XAVC", "qt  " })
    void mp4AndMovBrandsAreVideo(final String brand) {
        assertEquals(Optional.of(FileTypes.MP4),
                detect(bytes("\0\0\0\u0018ftyp" + brand + "\0\0\0\0"), Set.of(FileTypes.MP4)));
    }

    @Test
    void ftypCutBeforeTheBrandIsRefused() {
        assertEquals(Optional.empty(), detect(bytes("\0\0\0\u0018ftypis"), ALL));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            report.pdf              | application/pdf | report.pdf
            Report.PDF              | application/pdf | Report.pdf
            photo.jpeg              | image/jpeg      | photo.jpeg
            clip.mov                | video/mp4       | clip.mov
            virus.exe               | application/pdf | virus.exe.pdf
            photo.png               | image/jpeg      | photo.png.jpg
            noextension             | image/png       | noextension.png
            .pdf                    | application/pdf | .pdf.pdf
            ../../etc/passwd        | application/pdf | passwd.pdf
            C:\\temp\\a.pdf         | application/pdf | a.pdf
            folder/                 | application/pdf | file.pdf
            ..                      | application/pdf | ...pdf
            data                    | text/plain      | data.bin
            """)
    void cleanNameMatchesTheDetectedType(final String raw, final String type, final String expected) {
        assertEquals(expected, FileTypes.cleanName(raw, type));
    }

    @Test
    void cleanNameRemovesControlCharactersAndFillsAMissingName() {
        assertEquals("ab.pdf", FileTypes.cleanName("  a\r\n\0b.pdf  ", FileTypes.PDF));
        assertEquals("file.pdf", FileTypes.cleanName(null, FileTypes.PDF));
        assertEquals("file.pdf", FileTypes.cleanName("   ", FileTypes.PDF));
    }

    @Test
    void cleanNameIsCutBeforeTheExtension() {
        assertEquals("a".repeat(251) + ".pdf", FileTypes.cleanName("a".repeat(300) + ".pdf", FileTypes.PDF));
    }
}
