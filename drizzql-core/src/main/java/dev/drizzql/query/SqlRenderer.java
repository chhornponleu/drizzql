package dev.drizzql.query;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.SqlType;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialect;
import dev.drizzql.sql.DialectCapabilities;
import dev.drizzql.sql.UnsupportedDialectFeatureException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class SqlRenderer {
    private final Dialect dialect;
    private final StringBuilder sql = new StringBuilder();
    private final List<Bind<?>> binds = new ArrayList<>();
    private Table boundTable;
    private List<Table> additionalBoundTables;

    private SqlRenderer(Dialect dialect) {
        this.dialect = Objects.requireNonNull(dialect, "dialect");
    }

    static RenderedQuery render(Select query, Dialect dialect) {
        SqlRenderer renderer = new SqlRenderer(dialect);
        renderer.bindTable(query.table);
        query.joins.forEach(join -> renderer.bindTable(join.table()));
        if (query.projections.isEmpty()) {
            throw new IllegalStateException("A SELECT must project at least one expression");
        }
        renderer.sql.append("SELECT ");
        renderer.appendProjections(query.projections);
        renderer.sql.append(" FROM ");
        renderer.appendTable(query.table);
        for (Join join : query.joins) {
            renderer.sql.append(' ')
                    .append(join.type().sql())
                    .append(' ');
            renderer.appendTable(join.table());
            renderer.sql.append(" ON ");
            renderer.appendCondition(join.on());
        }
        if (query.where != null) {
            renderer.sql.append(" WHERE ");
            renderer.appendCondition(query.where);
        }
        if (!query.orderings.isEmpty()) {
            renderer.sql.append(" ORDER BY ");
            for (int i = 0; i < query.orderings.size(); i++) {
                if (i > 0) {
                    renderer.sql.append(", ");
                }
                Ordering ordering = query.orderings.get(i);
                renderer.appendExpression(ordering.expression(), null, ordering.expression());
                renderer.sql.append(' ').append(ordering.direction().name());
            }
        }
        renderer.appendPagination(query.limit, query.offset);
        return renderer.finish();
    }

    static RenderedQuery render(Insert query, Dialect dialect) {
        SqlRenderer renderer = new SqlRenderer(dialect);
        renderer.bindTable(query.table);
        if (query.assignments.isEmpty()) {
            throw new IllegalStateException("An INSERT must contain at least one assignment");
        }
        if (!query.returnedColumns.isEmpty() && query.generatedKey != null) {
            throw new IllegalArgumentException("Choose RETURNING rows or generated-key retrieval, not both");
        }
        renderer.sql.append("INSERT INTO ");
        renderer.appendTable(query.table);
        renderer.sql.append(" (");
        for (int i = 0; i < query.assignments.size(); i++) {
            if (i > 0) {
                renderer.sql.append(", ");
            }
            Assignment<?> assignment = query.assignments.get(i);
            renderer.requireColumnTable(assignment.column());
            renderer.sql.append(renderer.quote(assignment.column().name()));
        }
        renderer.sql.append(") VALUES (");
        for (int i = 0; i < query.assignments.size(); i++) {
            if (i > 0) {
                renderer.sql.append(", ");
            }
            Assignment<?> assignment = query.assignments.get(i);
            renderer.requireColumnTable(assignment.column());
            renderer.appendExpression(assignment.value(), assignment.column().sqlType(), assignment.column());
        }
        renderer.sql.append(')');
        renderer.requireReturnedRows(query.returnedColumns);
        renderer.appendReturning(query.returnedColumns);
        renderer.requireGeneratedKeys(query.generatedKey);
        return renderer.finish(query.returnedColumns, query.generatedKey);
    }

    static RenderedQuery render(Update query, Dialect dialect) {
        SqlRenderer renderer = new SqlRenderer(dialect);
        renderer.bindTable(query.table);
        if (query.assignments.isEmpty()) {
            throw new IllegalStateException("An UPDATE must contain at least one assignment");
        }
        if (query.where == null) {
            throw new IllegalStateException("An UPDATE requires an explicit WHERE condition");
        }
        renderer.sql.append("UPDATE ");
        renderer.appendTable(query.table);
        renderer.sql.append(" SET ");
        for (int i = 0; i < query.assignments.size(); i++) {
            if (i > 0) {
                renderer.sql.append(", ");
            }
            Assignment<?> assignment = query.assignments.get(i);
            renderer.requireColumnTable(assignment.column());
            renderer.sql.append(renderer.quote(assignment.column().name())).append(" = ");
            renderer.appendExpression(assignment.value(), assignment.column().sqlType(), assignment.column());
        }
        renderer.sql.append(" WHERE ");
        renderer.appendCondition(query.where);
        renderer.requireReturnedRows(query.returnedColumns);
        renderer.appendReturning(query.returnedColumns);
        return renderer.finish(query.returnedColumns, null);
    }

    static RenderedQuery render(Delete query, Dialect dialect) {
        SqlRenderer renderer = new SqlRenderer(dialect);
        renderer.bindTable(query.table);
        if (query.where == null) {
            throw new IllegalStateException("A DELETE requires an explicit WHERE condition");
        }
        renderer.sql.append("DELETE FROM ");
        renderer.appendTable(query.table);
        renderer.sql.append(" WHERE ");
        renderer.appendCondition(query.where);
        renderer.requireReturnedRows(query.returnedColumns);
        renderer.appendReturning(query.returnedColumns);
        return renderer.finish(query.returnedColumns, null);
    }

    private void bindTable(Table table) {
        Objects.requireNonNull(table, "table");
        if (boundTable == null) {
            boundTable = table;
            return;
        }
        if (tableIsBound(table)) {
            throw new IllegalArgumentException("Table " + table.qualifier() + " is bound more than once");
        }
        if (additionalBoundTables == null) {
            additionalBoundTables = new ArrayList<>(2);
        }
        additionalBoundTables.add(table);
    }

    private void appendProjections(List<Projection<?>> projections) {
        for (int i = 0; i < projections.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            Projection<?> projection = projections.get(i);
            appendExpression(projection.expression(), null, projection.expression());
            if (projection.alias() != null) {
                sql.append(" AS ").append(quote(projection.alias()));
            }
        }
    }

    private void appendTable(Table table) {
        if (table.schema() != null) {
            sql.append(quote(table.schema())).append('.');
        }
        sql.append(quote(table.name()));
        if (table.alias() != null) {
            sql.append(" AS ").append(quote(table.alias()));
        }
    }

    private void appendCondition(Condition condition) {
        if (condition instanceof BooleanCondition booleanCondition) {
            sql.append(booleanCondition.value ? "1 = 1" : "1 = 0");
            return;
        }
        if (condition instanceof ComparisonCondition comparison) {
            appendExpression(comparison.left, null, comparison.left);
            sql.append(' ').append(comparison.operator.sql()).append(' ');
            appendExpression(comparison.right, sqlTypeFor(comparison.left), comparison.left);
            return;
        }
        if (condition instanceof LikeCondition like) {
            appendExpression(like.left, null, like.left);
            sql.append(" LIKE ");
            appendExpression(like.pattern, SqlType.VARCHAR, like.left);
            return;
        }
        if (condition instanceof NullCondition nullCondition) {
            appendExpression(nullCondition.expression, null, nullCondition.expression);
            sql.append(nullCondition.isNull ? " IS NULL" : " IS NOT NULL");
            return;
        }
        if (condition instanceof InCondition inCondition) {
            appendExpression(inCondition.expression, null, inCondition.expression);
            sql.append(" IN (");
            SqlType sqlType = sqlTypeFor(inCondition.expression);
            for (int i = 0; i < inCondition.values.size(); i++) {
                if (i > 0) {
                    sql.append(", ");
                }
                appendExpression(inCondition.values.get(i), sqlType, inCondition.expression);
            }
            sql.append(')');
            return;
        }
        if (condition instanceof CompoundCondition compound) {
            sql.append('(');
            appendCondition(compound.left);
            sql.append(' ').append(compound.operator.name()).append(' ');
            appendCondition(compound.right);
            sql.append(')');
            return;
        }
        if (condition instanceof NotCondition not) {
            sql.append("NOT (");
            appendCondition(not.condition);
            sql.append(')');
            return;
        }
        throw new IllegalArgumentException("Unsupported condition implementation: "
                + condition.getClass().getTypeName());
    }

    private void appendExpression(Expression<?> expression, SqlType expectedType, Expression<?> source) {
        if (expression instanceof Column<?> column) {
            requireColumnTable(column);
            sql.append(quote(column.table().qualifier())).append('.').append(quote(column.name()));
            return;
        }
        if (expression instanceof Literal<?> literal) {
            sql.append('?');
            addBind(literal.value(), literal.javaType(),
                    expectedType == null ? SqlType.infer(literal.javaType()) : expectedType,
                    source == null ? literal : source);
            return;
        }
        throw new IllegalArgumentException("Unsupported expression implementation: "
                + expression.getClass().getTypeName());
    }

    private void appendPagination(Long limit, Long offset) {
        if (offset != null && limit == null) {
            throw new IllegalStateException("OFFSET requires an explicit LIMIT");
        }
        if (limit != null) {
            sql.append(switch (dialect.capabilities().paginationStyle()) {
                case LIMIT_OFFSET -> " LIMIT ?";
                case FETCH_FIRST -> " FETCH FIRST ? ROWS ONLY";
            });
            Literal<Long> limitLiteral = Literal.of(limit, Long.class);
            addBind(limit, Long.class, SqlType.BIGINT, limitLiteral);
        }
        if (offset != null) {
            sql.append(" OFFSET ?");
            Literal<Long> offsetLiteral = Literal.of(offset, Long.class);
            addBind(offset, Long.class, SqlType.BIGINT, offsetLiteral);
        }
    }

    private void appendReturning(List<Column<?>> columns) {
        if (columns.isEmpty()) {
            return;
        }
        sql.append(" RETURNING ");
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            Column<?> column = columns.get(i);
            requireColumnTable(column);
            sql.append(quote(column.name()));
        }
    }

    private void requireReturnedRows(List<Column<?>> columns) {
        DialectCapabilities capabilities = dialect.capabilities();
        if (!columns.isEmpty() && !capabilities.supportsReturnedRows()) {
            throw new UnsupportedDialectFeatureException(
                    dialect.displayName() + " cannot return rows from this statement; "
                            + "use the generated-key operation for a single insert");
        }
        if (columns.size() > capabilities.returnedColumnLimit()) {
            throw new UnsupportedDialectFeatureException(
                    dialect.displayName() + " supports at most "
                            + capabilities.returnedColumnLimit() + " returned columns");
        }
    }

    private void requireGeneratedKeys(Column<?> column) {
        if (column != null && !dialect.capabilities().supportsGeneratedKeys()) {
            throw new UnsupportedDialectFeatureException(
                    dialect.displayName() + " does not support JDBC generated keys");
        }
    }

    private void requireColumnTable(Column<?> column) {
        if (!tableIsBound(column.table())) {
            throw new IllegalStateException("Column " + column.table().qualifier() + "." + column.name()
                    + " is bound to an unbound table reference");
        }
    }

    private boolean tableIsBound(Table table) {
        if (boundTable == table) {
            return true;
        }
        if (additionalBoundTables != null) {
            for (Table additional : additionalBoundTables) {
                if (additional == table) {
                    return true;
                }
            }
        }
        return false;
    }

    private SqlType sqlTypeFor(Expression<?> expression) {
        if (expression instanceof Column<?> column) {
            return column.sqlType();
        }
        return SqlType.infer(expression.javaType());
    }

    private <T> void addBind(Object value, Class<T> javaType, SqlType sqlType, Expression<?> source) {
        binds.add(new Bind<>(value, javaType, sqlType, source));
    }

    private String quote(String identifier) {
        return dialect.quoteIdentifier(identifier);
    }

    private RenderedQuery finish() {
        return finish(List.of(), null);
    }

    private RenderedQuery finish(List<Column<?>> returnedColumns, Column<?> generatedKey) {
        return new RenderedQuery(sql.toString(), binds, returnedColumns, generatedKey);
    }
}
