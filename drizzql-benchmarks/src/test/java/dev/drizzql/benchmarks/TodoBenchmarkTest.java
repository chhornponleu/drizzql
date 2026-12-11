package dev.drizzql.benchmarks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TodoBenchmarkTest {
    @Test
    void exercisesAllOperationsAndCleansUp(@TempDir Path temp) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PrintStream output = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            TodoBenchmark.run(new TodoBenchmark.Options(List.of(7), 3, 2, 1, true), output, temp);
        }
        String text = bytes.toString(StandardCharsets.UTF_8);
        assertTrue(text.contains("JPA uses Hibernate as its provider"));
        assertTrue(text.contains("CPU %"));
        assertTrue(text.contains("Peak +JVM MiB"));
        assertTrue(text.contains("N/A"));
        for (String engine : List.of("Drizzql", "Hibernate Session", "JPA (Hibernate)", "MyBatis", "Spring JdbcTemplate")) {
            for (String operation : List.of("insert", "update", "list", "find", "delete")) {
                assertTrue(text.lines().anyMatch(line -> line.startsWith(engine) && line.contains(operation)),
                        () -> "Missing " + engine + " " + operation + " in " + text);
            }
        }
        try (var files = Files.list(temp)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void validatesArgumentsAndPreservesRequestedSizes() {
        TodoBenchmark.Options options = TodoBenchmark.Options.parse(new String[] {
                "--sizes=10,21", "--batch-size=4", "--warmup=0", "--runs=2", "--resources"
        });
        assertEquals(List.of(10, 21), options.sizes());
        assertEquals(4, options.batchSize());
        assertEquals(0, options.warmup());
        assertEquals(2, options.runs());
        assertTrue(options.resources());
        assertThrows(IllegalArgumentException.class, () -> TodoBenchmark.Options.parse(new String[] {"--sizes=0"}));
        assertThrows(IllegalArgumentException.class, () -> TodoBenchmark.Options.parse(new String[] {"--batch-size=0"}));
        assertThrows(IllegalArgumentException.class, () -> TodoBenchmark.Options.parse(new String[] {"--warmup=-1"}));
        assertThrows(IllegalArgumentException.class, () -> TodoBenchmark.Options.parse(new String[] {"--runs=0"}));
        assertThrows(IllegalArgumentException.class, () -> TodoBenchmark.Options.parse(new String[] {"--unknown=1"}));
    }
}
