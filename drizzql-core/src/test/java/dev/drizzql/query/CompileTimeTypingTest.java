package dev.drizzql.query;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;

final class CompileTimeTypingTest {
    private static final String TABLE = """
            import dev.drizzql.query.Select;
            import dev.drizzql.query.Update;
            import dev.drizzql.schema.*;
            final class Task {
              static final class TableDef extends Table {
                static final TableDef TASKS = new TableDef();
                final ComparableColumn<Long> id = bigintColumn("id", false);
                final StringColumn title = varcharColumn("title", false);
                private TableDef() { super("tasks"); }
              }
            }
            """;

    @Test
    void stringLikeAndTypedSelectionCompile() throws Exception {
        assertTrue(compile("""
                %s
                final class Valid {
                  static void query() {
                    Select.from(Task.TableDef.TASKS)
                      .select(Task.TableDef.TASKS.id, Task.TableDef.TASKS.title)
                      .where(Task.TableDef.TASKS.title.like("fix%%"));
                  }
                }
                """.formatted(TABLE)));
    }

    @Test
    void numericLikeFailsCompilation() throws Exception {
        assertFalse(compile("""
                %s
                final class InvalidLike {
                  static void query() {
                    Task.TableDef.TASKS.id.like("1%%");
                  }
                }
                """.formatted(TABLE)));
    }

    @Test
    void assigningStringToNumericColumnFailsCompilation() throws Exception {
        assertFalse(compile("""
                %s
                final class InvalidAssignment {
                  static void query() {
                    Update.table(Task.TableDef.TASKS).set(Task.TableDef.TASKS.id, "wrong");
                  }
                }
                """.formatted(TABLE)));
    }

    @Test
    void tableFirstAssignmentRetainsColumnTypes() throws Exception {
        assertTrue(compile("""
                import dev.drizzql.jdbc.Drizzql;
                %s
                final class Valid {
                  static int query(Drizzql db) {
                    return db.update(Task.TableDef.TASKS)
                      .set(Task.TableDef.TASKS.id, 1L)
                      .where(Task.TableDef.TASKS.id.eq(1L));
                  }
                }
                """.formatted(TABLE)));
        assertFalse(compile("""
                import dev.drizzql.jdbc.Drizzql;
                %s
                final class InvalidAssignment {
                  static void query(Drizzql db) {
                    db.update(Task.TableDef.TASKS)
                      .set(Task.TableDef.TASKS.id, "wrong");
                  }
                }
                """.formatted(TABLE)));
    }

    @Test
    void tableFirstSelectRetainsProjectionAndConditionTypes() throws Exception {
        assertTrue(compile("""
                import dev.drizzql.jdbc.Drizzql;
                import java.util.List;
                %s
                record TaskRow(long id, String title) {}
                final class Valid {
                  static List<TaskRow> query(Drizzql db) {
                    return db.select(Task.TableDef.TASKS)
                      .select(Task.TableDef.TASKS.id, Task.TableDef.TASKS.title)
                      .where(Task.TableDef.TASKS.id.eq(1L))
                      .list(TaskRow.class);
                  }
                }
                """.formatted(TABLE)));
        assertFalse(compile("""
                import dev.drizzql.jdbc.Drizzql;
                %s
                final class InvalidLike {
                  static void query(Drizzql db) {
                    db.select(Task.TableDef.TASKS)
                      .select(Task.TableDef.TASKS.id)
                      .where(Task.TableDef.TASKS.id.like("1%%"));
                  }
                }
                """.formatted(TABLE)));
    }

    @Test
    void relationDescriptorsCheckParentAndNestedRecordTypes() throws Exception {
        String declarations = """
                import dev.drizzql.relation.*;
                record Project(long id) {}
                record Task(long id) {}
                record User(long id) {}
                final class Example {
                  static Relation<Project, Task> tasks;
                  static Relation<Task, User> assignee;
                  static void query(RelationQuery<Project> projects) {
                    %s
                  }
                }
                """;
        assertTrue(compile(declarations.formatted(
                "projects.with(tasks, edge -> edge.with(assignee));")));
        assertFalse(compile(declarations.formatted("projects.with(assignee);")));
    }

    private boolean compile(String source) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("The Java compiler is required for compile-time tests");
        }
        Path directory = Files.createTempDirectory("drizzql-compile-test");
        Path sourceFile = directory.resolve("Example.java");
        Files.writeString(sourceFile, source, StandardCharsets.UTF_8);
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(diagnostics, null, null)) {
            Iterable<? extends JavaFileObject> files = manager.getJavaFileObjects(sourceFile.toFile());
            List<String> options = List.of(
                    "--release", "21",
                    "-classpath", System.getProperty("java.class.path"),
                    "-d", directory.toString());
            return Boolean.TRUE.equals(compiler.getTask(null, manager, diagnostics, options, null, files).call());
        }
    }
}
