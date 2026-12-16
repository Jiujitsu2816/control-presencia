package software.ulpgc.presencia;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Reglas de dependencia del nucleo. Que el core no use JDBC, HTTP ni Jackson ya lo impone Maven
 * (el modulo no tiene esas dependencias); aqui se comprueba lo que Maven no puede ver: que el
 * dominio no depende de la capa de aplicacion y que el core solo usa el JDK.
 */
class ArchitectureTest {
    private static final Path SOURCES = Path.of("src", "main", "java", "software", "ulpgc", "presencia");

    @Test
    void domainDoesNotDependOnTheApplicationLayer() throws IOException {
        assertEquals(List.of(), violations("domain", line -> line.contains("software.ulpgc.presencia.application")));
    }

    @Test
    void coreOnlyUsesTheJdkAndItself() throws IOException {
        assertEquals(List.of(), violations("", line -> !line.matches("import (static )?(java\\.|software\\.ulpgc\\.presencia\\.).*")));
    }

    private static List<String> violations(String layer, java.util.function.Predicate<String> forbidden) throws IOException {
        try (Stream<Path> files = Files.walk(SOURCES.resolve(layer))) {
            return files.filter(f -> f.toString().endsWith(".java")).flatMap(file -> {
                try {
                    return Files.readAllLines(file).stream()
                            .filter(line -> line.startsWith("import "))
                            .filter(forbidden)
                            .map(line -> SOURCES.relativize(file) + ": " + line);
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
        }
    }
}
