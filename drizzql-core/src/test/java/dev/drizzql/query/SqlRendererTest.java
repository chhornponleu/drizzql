package dev.drizzql.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.SqlType;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialect;
import dev.drizzql.sql.Dialects;
import dev.drizzql.sql.UnsupportedDialectFeatureException;
import java.util.List;
import org.junit.jupiter.api.Test;

final class SqlRendererTest {
    @Test
    void rendersSelectionWithTypedOrderedBindsForPostgresqlAndSqlite() {
        Select query = Select.from(Tasks.TASKS)
                .select(Tasks.ID, Tasks.TITLE)
                .where(Tasks.ID.eq(7L).and(Tasks.TITLE.like("fix%")))
                .orderBy(Tasks.ID.desc(), Tasks.TITLE.asc())
                .limit(20)
                .offset(5);

        String expectedSql = "SELECT \"tasks\".\"id\", \"tasks\".\"title\" FROM \"tasks\""
                + " WHERE (\"tasks\".\"id\" = ? AND \"tasks\".\"title\" LIKE ?)"
                + " ORDER BY \"tasks\".\"id\" DESC, \"tasks\".\"title\" ASC LIMIT ? OFFSET ?";

        for (Dialect dialect : List.of(Dialects.POSTGRESQL, Dialects.SQLITE)) {
            RenderedQuery rendered = query.render(dialect);
            assertEquals(expectedSql, rendered.sql());
            assertEquals(List.of(7L, "fix%", 20L, 5L),
                    rendered.binds().stream().map(Bind::value).toList());
            assertEquals(List.of(SqlType.BIGINT, SqlType.VARCHAR, SqlType.BIGINT, SqlType.BIGINT),
                    rendered.binds().stream().map(Bind::sqlType).toList());
            assertEquals(List.of(Tasks.ID, Tasks.TITLE, Long.class, Long.class),
                    rendered.binds().stream()
                            .map(bind -> bind.source() instanceof Column<?> ? bind.source() : bind.javaType())
                            .toList());
        }
    }

    @Test
    void rendersMySqlIdentifierQuoting() {
        RenderedQuery rendered = Select.from(Tasks.TASKS)
                .select(Tasks.ID.as("task_id"))
                .select(Tasks.TITLE)
                .where(Tasks.ID.eq(11L))
                .render(Dialects.MYSQL_84);

        assertEquals("SELECT `tasks`.`id` AS `task_id`, `tasks`.`title` FROM `tasks`"
                + " WHERE `tasks`.`id` = ?", rendered.sql());
        assertEquals(11L, rendered.binds().getFirst().value());
    }

    @Test
    void aliasesProduceDistinctColumnReferences() {
        Table assignee = Tasks.TASKS.as("t2");
        Column<Long> assigneeId = assignee.column(Tasks.ID);

        RenderedQuery rendered = Select.from(Tasks.TASKS)
                .innerJoin(assignee, Tasks.ID.eq(assigneeId))
                .select(Tasks.ID)
                .select(assigneeId.as("linked_id"))
                .render(Dialects.POSTGRESQL);

        assertFalse(Tasks.ID == assigneeId);
        assertEquals("\"tasks\".\"id\" = \"t2\".\"id\"",
                rendered.sql().substring(rendered.sql().indexOf(" ON ") + 4));
        assertEquals(assigneeId, rendered.binds().size() == 0 ? assigneeId : null);
    }

    @Test
    void emptyMembershipIsAFalseCondition() {
        assertEquals("SELECT \"tasks\".\"id\" FROM \"tasks\" WHERE 1 = 0",
                Select.from(Tasks.TASKS)
                        .select(Tasks.ID)
                        .where(Tasks.ID.in(List.of()))
                        .render(Dialects.SQLITE)
                        .sql());
    }

    @Test
    void rejectsUnboundAliasesAtRenderTime() {
        Table alias = Tasks.TASKS.as("other");
        Column<Long> aliasId = alias.column(Tasks.ID);

        assertThrows(IllegalStateException.class,
                () -> Select.from(Tasks.TASKS).select(Tasks.ID).where(aliasId.eq(1L)).render(Dialects.SQLITE));
    }

    @Test
    void rendersCrudForEachDialectAndPreservesNullBindStorageType() {
        RenderedQuery insert = Insert.into(Tasks.TASKS)
                .set(Tasks.ID, 12L)
                .set(Tasks.TITLE, (String) null)
                .returning(Tasks.ID, Tasks.TITLE)
                .render(Dialects.SQLITE);
        assertEquals("INSERT INTO \"tasks\" (\"id\", \"title\") VALUES (?, ?) RETURNING \"id\", \"title\"",
                insert.sql());
        assertEquals(null, insert.binds().get(1).value());
        assertEquals(SqlType.VARCHAR, insert.binds().get(1).sqlType());

        assertThrows(UnsupportedDialectFeatureException.class,
                () -> Update.table(Tasks.TASKS)
                        .set(Tasks.TITLE, "done")
                        .where(Tasks.ID.eq(12L))
                        .returning(Tasks.ID, Tasks.TITLE)
                        .render(Dialects.MYSQL_84));

        assertEquals("UPDATE `tasks` SET `title` = ? WHERE `tasks`.`id` = ?",
                Update.table(Tasks.TASKS)
                        .set(Tasks.TITLE, "done")
                        .where(Tasks.ID.eq(12L))
                        .render(Dialects.MYSQL_84)
                        .sql());
    }

    @Test
    void mysqlGeneratedKeyUsesSingleInsertJdbcMetadata() {
        RenderedQuery rendered = Insert.into(Tasks.TASKS)
                .set(Tasks.TITLE, "typed")
                .generatedKey(Tasks.ID)
                .render(Dialects.MYSQL_84);

        assertEquals("INSERT INTO `tasks` (`title`) VALUES (?)", rendered.sql());
        assertTrue(rendered.requestsGeneratedKey());
        assertEquals(Tasks.ID, rendered.generatedKey());
    }

    @Test
    void rendersMultiRowInsertWithOrderedBindsAndReturning() {
        RenderedQuery rendered = Insert.into(Tasks.TASKS)
                .values(
                        Insert.row()
                                .set(Tasks.ID, 1L)
                                .set(Tasks.TITLE, "one"),
                        Insert.row()
                                .set(Tasks.ID, 2L)
                                .set(Tasks.TITLE, "two"))
                .returning(Tasks.ID, Tasks.TITLE)
                .render(Dialects.POSTGRESQL);

        assertEquals(
                "INSERT INTO \"tasks\" (\"id\", \"title\") VALUES (?, ?), (?, ?) "
                        + "RETURNING \"id\", \"title\"",
                rendered.sql());
        assertEquals(List.of(1L, "one", 2L, "two"),
                rendered.binds().stream().map(Bind::value).toList());
    }

    @Test
    void rendersConflictUpdatesForEachDialect() {
        Insert onConflict = Insert.into(Tasks.TASKS)
                .set(Tasks.ID, 7L)
                .set(Tasks.TITLE, "incoming")
                .onConflictDoUpdate(ConflictUpdate.target(Tasks.ID)
                        .set(Tasks.TITLE, Tasks.TITLE.excluded()));

        String expected = "INSERT INTO \"tasks\" (\"id\", \"title\") VALUES (?, ?) "
                + "ON CONFLICT (\"id\") DO UPDATE SET \"title\" = excluded.\"title\"";
        assertEquals(expected, onConflict.render(Dialects.POSTGRESQL).sql());
        assertEquals(expected, onConflict.render(Dialects.SQLITE).sql());
        assertThrows(UnsupportedDialectFeatureException.class,
                () -> onConflict.render(Dialects.MYSQL_84));

        RenderedQuery duplicateKey = Insert.into(Tasks.TASKS)
                .set(Tasks.ID, 7L)
                .set(Tasks.TITLE, "incoming")
                .onDuplicateKeyUpdate(ConflictUpdate.any()
                        .set(Tasks.TITLE, Tasks.TITLE.excluded()))
                .render(Dialects.MYSQL_84);
        assertEquals(
                "INSERT INTO `tasks` (`id`, `title`) VALUES (?, ?) "
                        + "ON DUPLICATE KEY UPDATE `title` = VALUES(`title`)",
                duplicateKey.sql());
        assertEquals(List.of(7L, "incoming"),
                duplicateKey.binds().stream().map(Bind::value).toList());
    }

    @Test
    void rendersConflictUpdateLiteralsDoNothingAndValidatesShape() {
        RenderedQuery update = Insert.into(Tasks.TASKS)
                .set(Tasks.ID, 7L)
                .set(Tasks.TITLE, "incoming")
                .onConflictDoUpdate(ConflictUpdate.target(Tasks.ID)
                        .set(Tasks.TITLE, "stored")
                        .where(Tasks.ID.eq(7L)))
                .render(Dialects.POSTGRESQL);
        assertEquals(
                "INSERT INTO \"tasks\" (\"id\", \"title\") VALUES (?, ?) "
                        + "ON CONFLICT (\"id\") DO UPDATE SET \"title\" = ? "
                        + "WHERE \"tasks\".\"id\" = ?",
                update.sql());
        assertEquals(List.of(7L, "incoming", "stored", 7L),
                update.binds().stream().map(Bind::value).toList());

        assertEquals(
                "INSERT INTO \"tasks\" (\"id\", \"title\") VALUES (?, ?) "
                        + "ON CONFLICT (\"id\") DO NOTHING",
                Insert.into(Tasks.TASKS)
                        .set(Tasks.ID, 7L)
                        .set(Tasks.TITLE, "incoming")
                        .onConflictDoNothing(Tasks.ID)
                        .render(Dialects.SQLITE)
                        .sql());

        assertThrows(IllegalArgumentException.class, () ->
                Insert.into(Tasks.TASKS)
                        .values(
                                Insert.row().set(Tasks.ID, 1L).set(Tasks.TITLE, "one"),
                                Insert.row().set(Tasks.TITLE, "two").set(Tasks.ID, 2L))
                        .render(Dialects.SQLITE));
        assertThrows(IllegalArgumentException.class, () ->
                Insert.into(Tasks.TASKS)
                        .values(
                                Insert.row().set(Tasks.ID, 1L).set(Tasks.TITLE, "one"),
                                Insert.row().set(Tasks.ID, 2L).set(Tasks.TITLE, "two"))
                        .generatedKey(Tasks.ID)
                        .render(Dialects.SQLITE));
        assertThrows(UnsupportedDialectFeatureException.class, () ->
                Insert.into(Tasks.TASKS)
                        .set(Tasks.TITLE, "one")
                        .onConflictDoNothing()
                        .generatedKey(Tasks.ID)
                        .render(Dialects.SQLITE));
    }
}
