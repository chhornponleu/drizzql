package dev.drizzql.relation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.jdbc.RowMapper;
import dev.drizzql.query.Bind;
import dev.drizzql.query.RenderedQuery;
import dev.drizzql.query.Select;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.SqlType;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialect;
import dev.drizzql.sql.Dialects;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

final class RelationLoaderTest {
    @Test
    void singleColumnBatchesUseInWithOrderedTypedBindsAcrossDialects() {
        for (Dialect dialect : List.of(Dialects.POSTGRESQL, Dialects.MYSQL_84, Dialects.SQLITE)) {
            RecordingExecutor executor = new RecordingExecutor(dialect);
            RelationLoader loader = new RelationLoader(executor);
            loader.load(
                    Relationship.oneToMany(Parents.KEY, Children.PARENT_KEY),
                    List.of(new ParentKey(8L), new ParentKey(null), new ParentKey(3L),
                            new ParentKey(8L), new ParentKey(9L)),
                    value -> RowKey.of(value.value()),
                    Select.from(Children.TABLE).select(Children.ID).where(Children.NAME.eq("fixed")),
                    Child.class,
                    RelationOptions.bindBudget(3));

            assertEquals(2, executor.queries.size());
            RenderedQuery first = executor.queries.getFirst();
            char quote = dialect.capabilities().identifierQuote();
            String column = quote + "children" + quote + "." + quote + "parent_id" + quote;
            assertTrue(first.sql().contains(column + " IN (?, ?)"), first.sql());
            assertFalse(first.sql().contains(" OR "), first.sql());
            assertEquals(List.of("fixed", 8L, 3L), first.binds().stream().map(Bind::value).toList());
            assertEquals(List.of(String.class, Long.class, Long.class),
                    first.binds().stream().map(Bind::javaType).toList());
            assertEquals(List.of(SqlType.VARCHAR, SqlType.BIGINT, SqlType.BIGINT),
                    first.binds().stream().map(Bind::sqlType).toList());
            assertTrue(executor.queries.getLast().sql().contains(column + " IN (?)"));
            assertEquals(List.of("fixed", 9L),
                    executor.queries.getLast().binds().stream().map(Bind::value).toList());
        }
    }

    @Test
    void manyToManyUsesInOnTheJunctionOwnerKey() {
        RecordingExecutor executor = new RecordingExecutor(Dialects.SQLITE);
        new RelationLoader(executor).load(
                Relationship.manyToMany(Parents.KEY, Links.PARENT_KEY, Links.CHILD_KEY, Children.KEY),
                List.of(1L, 2L),
                value -> RowKey.of(value),
                Select.from(Children.TABLE).select(Children.ID),
                Child.class);

        assertEquals(1, executor.queries.size());
        RenderedQuery query = executor.queries.getFirst();
        assertTrue(query.sql().contains("\"links\".\"parent_id\" IN (?, ?)"), query.sql());
        assertEquals(List.of(1L, 2L), query.binds().stream().map(Bind::value).toList());
    }

    @Test
    void rejectsIncorrectKeyTypesAndSkipsNullKeys() {
        RecordingExecutor executor = new RecordingExecutor(Dialects.SQLITE);
        RelationLoader loader = new RelationLoader(executor);
        Relationship relation = Relationship.oneToMany(Parents.KEY, Children.PARENT_KEY);
        Select query = Select.from(Children.TABLE).select(Children.ID);
        assertThrows(IllegalArgumentException.class,
                () -> loader.load(relation, List.of("wrong"), RowKey::of, query, Child.class));
        loader.load(relation, List.of(new ParentKey(null)), value -> RowKey.of(value.value()), query, Child.class);
        assertTrue(executor.queries.isEmpty());
    }

    record ParentKey(Long value) {
    }

    record Child(long id) {
    }

    private static final class RecordingExecutor implements QueryExecutor {
        private final Dialect dialect;
        private final List<RenderedQuery> queries = new ArrayList<>();

        private RecordingExecutor(Dialect dialect) {
            this.dialect = dialect;
        }

        @Override
        public Dialect dialect() {
            return dialect;
        }

        @Override
        public <T> List<T> select(Select query, RowMapper<T> mapper) {
            queries.add(query.render(dialect));
            return List.of();
        }
    }

    private static final class Parents extends Table {
        static final Parents TABLE = new Parents();
        static final Key KEY = Key.of(TABLE.id);
        private final ComparableColumn<Long> id;

        private Parents() {
            super("parents");
            id = bigintColumn("id", false);
        }
    }

    private static final class Children extends Table {
        static final Children TABLE = new Children();
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn NAME = TABLE.name;
        static final Key KEY = Key.of(ID);
        static final Key PARENT_KEY = Key.of(TABLE.parentId);
        private final ComparableColumn<Long> id;
        private final ComparableColumn<Long> parentId;
        private final StringColumn name;

        private Children() {
            super("children");
            id = bigintColumn("id", false);
            parentId = bigintColumn("parent_id", false);
            name = varcharColumn("name", false);
        }
    }

    private static final class Links extends Table {
        static final Links TABLE = new Links();
        static final Key PARENT_KEY = Key.of(TABLE.parentId);
        static final Key CHILD_KEY = Key.of(TABLE.childId);
        private final ComparableColumn<Long> parentId;
        private final ComparableColumn<Long> childId;

        private Links() {
            super("links");
            parentId = bigintColumn("parent_id", false);
            childId = bigintColumn("child_id", false);
        }
    }
}
