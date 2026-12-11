package dev.drizzql.benchmarks;

import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.function.Consumer;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

public final class TodoBenchmark {
    private TodoBenchmark() {
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("org.jboss.logging.provider", "slf4j");
        System.setProperty("org.slf4j.simpleLogger.defaultLogLevel", "warn");
        Options options = Options.parse(args);
        run(options, System.out, Path.of(System.getProperty("java.io.tmpdir")));
    }

    static void run(Options options, PrintStream out, Path temporaryParent) throws Exception {
        out.printf("Java %s; %s %s; processors %d; max heap %.1f GiB%n",
                System.getProperty("java.version"), System.getProperty("os.name"),
                System.getProperty("os.arch"), Runtime.getRuntime().availableProcessors(),
                Runtime.getRuntime().maxMemory() / 1073741824.0);
        out.printf("SQLite JDBC %s; Hibernate %s; batch size %,d; warmup %,d; runs %d%n",
                org.sqlite.SQLiteJDBCLoader.getVersion(), hibernateVersion(),
                options.batchSize(), options.warmup(), options.runs());
        out.println("JPA uses Hibernate as its provider; MyBatis and JdbcTemplate run hand-written SQL. Times include row checks and transaction boundaries.");
        if (options.warmup() > 0) {
            for (Engine engine : Engine.values()) {
                scenario(engine, options.warmup(), options.batchSize(), temporaryParent, ignored -> { });
            }
        }
        out.printf("%-20s %3s %10s %-10s %11s %12s %15s%n",
                "Implementation", "Run", "Rows", "Operation", "Seconds", "us/row", "rows/s");
        for (int run = 1; run <= options.runs(); run++) {
            for (int size : options.sizes()) {
                for (Engine engine : Engine.values()) {
                    int runNumber = run;
                    scenario(engine, size, options.batchSize(), temporaryParent, result -> {
                        double seconds = result.nanos() / 1_000_000_000.0;
                        out.printf(Locale.ROOT, "%-20s %3d %,10d %-10s %,11.3f %,12.2f %,15.0f%n",
                                engine.label, runNumber, size, result.operation(), seconds,
                                result.nanos() / 1000.0 / size, size / seconds);
                        out.flush();
                    });
                }
            }
        }
    }

    private static String hibernateVersion() throws Exception {
        Properties properties = new Properties();
        try (InputStream input = TodoBenchmark.class.getResourceAsStream("/benchmark.properties")) {
            if (input == null) {
                throw new IllegalStateException("Missing benchmark build metadata");
            }
            properties.load(input);
        }
        String version = properties.getProperty("hibernate.version");
        if (version == null || version.isBlank() || version.contains("${")) {
            throw new IllegalStateException("Missing Hibernate version in benchmark build metadata");
        }
        return version;
    }

    private static void scenario(Engine engine, int rows, int batchSize, Path parent,
                                 Consumer<Result> result) throws Exception {
        Path directory = Files.createTempDirectory(parent, "drizzql-benchmark-");
        Path database = directory.resolve("todos.sqlite");
        try {
            SQLiteConfig config = new SQLiteConfig();
            config.setJournalMode(SQLiteConfig.JournalMode.DELETE);
            config.setSynchronous(SQLiteConfig.SynchronousMode.FULL);
            SQLiteDataSource dataSource = new SQLiteDataSource(config);
            dataSource.setUrl("jdbc:sqlite:" + database.toAbsolutePath());
            try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
                statement.execute("CREATE TABLE todos (id INTEGER PRIMARY KEY, title TEXT NOT NULL, completed INTEGER NOT NULL)");
            }
            try (TodoWorkload workload = engine.create(dataSource)) {
                Result insert = timed("insert", () -> workload.insert(rows, batchSize));
                verify(dataSource, rows, 0);
                result.accept(insert);
                Result update = timed("update", () -> workload.update(rows, batchSize));
                verify(dataSource, rows, rows);
                result.accept(update);
                result.accept(timed("list", () -> workload.list(rows)));
                result.accept(timed("find", () -> workload.find(rows, batchSize)));
                Result delete = timed("delete", () -> workload.delete(rows, batchSize));
                verify(dataSource, 0, 0);
                result.accept(delete);
            }
        } finally {
            Files.deleteIfExists(database);
            Files.deleteIfExists(directory.resolve("todos.sqlite-journal"));
            Files.deleteIfExists(directory.resolve("todos.sqlite-wal"));
            Files.deleteIfExists(directory.resolve("todos.sqlite-shm"));
            Files.deleteIfExists(directory);
        }
    }

    private static Result timed(String operation, Runnable action) {
        long start = System.nanoTime();
        action.run();
        return new Result(operation, System.nanoTime() - start);
    }

    private static void verify(SQLiteDataSource dataSource, int rows, int completed) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT COUNT(*), COALESCE(SUM(completed), 0), MIN(id), MAX(id) FROM todos")) {
            if (!result.next() || result.getLong(1) != rows || result.getLong(2) != completed
                    || (rows > 0 && (result.getLong(3) != 1 || result.getLong(4) != rows))) {
                throw new IllegalStateException("Database contents do not match the expected workload");
            }
        }
    }

    private enum Engine {
        DRIZZQL("Drizzql") {
            TodoWorkload create(SQLiteDataSource dataSource) { return new DrizzqlWorkload(dataSource); }
        },
        HIBERNATE("Hibernate Session") {
            TodoWorkload create(SQLiteDataSource dataSource) { return new OrmWorkload.Hibernate(dataSource); }
        },
        JPA("JPA (Hibernate)") {
            TodoWorkload create(SQLiteDataSource dataSource) { return new OrmWorkload.Jpa(dataSource); }
        },
        MYBATIS("MyBatis") {
            TodoWorkload create(SQLiteDataSource dataSource) { return new MyBatisWorkload(dataSource); }
        },
        JDBC_TEMPLATE("Spring JdbcTemplate") {
            TodoWorkload create(SQLiteDataSource dataSource) { return new JdbcTemplateWorkload(dataSource); }
        };

        private final String label;
        Engine(String label) { this.label = label; }
        abstract TodoWorkload create(SQLiteDataSource dataSource);
    }

    record Result(String operation, long nanos) {
    }

    record Options(List<Integer> sizes, int batchSize, int warmup, int runs) {
        Options {
            sizes = List.copyOf(sizes);
            if (sizes.isEmpty() || sizes.stream().anyMatch(size -> size <= 0)
                    || batchSize <= 0 || warmup < 0 || runs <= 0) {
                throw new IllegalArgumentException("Sizes, batch size and runs must be positive; warmup must be nonnegative");
            }
        }

        static Options parse(String[] args) {
            List<Integer> sizes = List.of(100_000, 500_000, 1_000_000);
            int batchSize = 1_000;
            int warmup = 1_000;
            int runs = 1;
            for (String arg : args) {
                String[] parts = arg.split("=", 2);
                if (parts.length != 2 || parts[1].isBlank()) {
                    throw new IllegalArgumentException("Expected --sizes=N,N, --batch-size=N, --warmup=N or --runs=N: " + arg);
                }
                switch (parts[0]) {
                    case "--sizes" -> {
                        sizes = new ArrayList<>();
                        for (String value : parts[1].split(",", -1)) {
                            sizes.add(Integer.parseInt(value));
                        }
                    }
                    case "--batch-size" -> batchSize = Integer.parseInt(parts[1]);
                    case "--warmup" -> warmup = Integer.parseInt(parts[1]);
                    case "--runs" -> runs = Integer.parseInt(parts[1]);
                    default -> throw new IllegalArgumentException("Unknown option: " + parts[0]);
                }
            }
            return new Options(sizes, batchSize, warmup, runs);
        }
    }
}
