package software.ulpgc.presencia;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Los adaptadores de entrada (HTTP) y de salida (persistencia) no se conocen entre si. */
class AdapterIndependenceTest {
    private static final Path SOURCES = Path.of("src", "main", "java", "software", "ulpgc", "presencia", "infrastructure");

    @Test
    void persistenceAndHttpAdaptersAreIndependent() throws IOException {
        assertEquals(List.of(), violations("persistence", "software.ulpgc.presencia.infrastructure.http"));
        assertEquals(List.of(), violations("http", "software.ulpgc.presencia.infrastructure.persistence", "java.sql"));
    }

    private static List<String> violations(String adapter, String... forbidden) throws IOException {
        try (Stream<Path> files = Files.walk(SOURCES.resolve(adapter))) {
            return files.filter(f -> f.toString().endsWith(".java")).flatMap(file -> {
                try {
                    return Files.readAllLines(file).stream()
                            .filter(line -> line.startsWith("import "))
                            .filter(line -> Stream.of(forbidden).anyMatch(line::contains))
                            .map(line -> SOURCES.relativize(file) + ": " + line);
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
        }
    }
}
