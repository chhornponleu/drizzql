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
    private boolean conflictUpdateContext;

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
        if (query.rows.isEmpty()) {
            throw new IllegalStateException("An INSERT must contain at least one assignment");
        }
        if (!query.returnedColumns.isEmpty() && query.generatedKey != null) {
            throw new IllegalArgumentException("Choose RETURNING rows or generated-key retrieval, not both");
        }
        if (query.generatedKey != null && query.rows.size() > 1) {
            throw new IllegalArgumentException("Generated-key retrieval supports only a single inserted row");
        }
        if (query.generatedKey != null && query.conflict != null) {
            throw new UnsupportedDialectFeatureException(
                    "Generated-key retrieval is not supported for conflict inserts; use RETURNING rows");
        }
        renderer.sql.append("INSERT INTO ");
        renderer.appendTable(query.table);
        renderer.sql.append(" (");
        List<Assignment<?>> firstRow = query.rows.getFirst();
        if (firstRow.isEmpty()) {
            throw new IllegalStateException("An INSERT row must contain at least one assignment");
        }
        for (int index = 0; index < firstRow.size(); index++) {
            if (index > 0) {
                renderer.sql.append(", ");
            }
            Assignment<?> assignment = firstRow.get(index);
            renderer.requireColumnTable(assignment.column());
            renderer.sql.append(renderer.quote(assignment.column().name()));
        }
        renderer.sql.append(") VALUES ");
        for (int rowIndex = 0; rowIndex < query.rows.size(); rowIndex++) {
            if (rowIndex > 0) {
                renderer.sql.append(", ");
            }
            List<Assignment<?>> row = query.rows.get(rowIndex);
            if (row.size() != firstRow.size()) {
                throw new IllegalArgumentException("Every inserted row must contain the same columns");
            }
            renderer.sql.append('(');
            for (int columnIndex = 0; columnIndex < row.size(); columnIndex++) {
                if (columnIndex > 0) {
                    renderer.sql.append(", ");
                }
                Assignment<?> assignment = row.get(columnIndex);
                Assignment<?> expected = firstRow.get(columnIndex);
                renderer.requireColumnTable(assignment.column());
                if (assignment.column() != expected.column()) {
                    throw new IllegalArgumentException(
                            "Every inserted row must use the same columns in the same order");
                }
                renderer.appendExpression(
                        assignment.value(), assignment.column().sqlType(), assignment.column());
            }
            renderer.sql.append(')');
        }
        if (query.conflict != null) {
            renderer.appendConflict(query.conflict);
        }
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
        if (expression instanceof Excluded<?> excluded) {
            if (!conflictUpdateContext) {
                throw new IllegalStateException("Excluded values are valid only in a conflict update");
            }
            requireColumnTable(excluded.column());
            if (dialect.capabilities().conflictStyle()
                    == DialectCapabilities.ConflictStyle.ON_DUPLICATE_KEY) {
                sql.append("VALUES(").append(quote(excluded.column().name())).append(')');
            } else {
                sql.append("excluded.").append(quote(excluded.column().name()));
            }
            return;
        }
        throw new IllegalArgumentException("Unsupported expression implementation: "
                + expression.getClass().getTypeName());
    }

    private void appendConflict(ConflictClause conflict) {
        DialectCapabilities.ConflictStyle style = dialect.capabilities().conflictStyle();
        if (conflict.kind() == ConflictClause.Kind.ON_CONFLICT_DO_NOTHING) {
            if (style != DialectCapabilities.ConflictStyle.ON_CONFLICT) {
                throw new UnsupportedDialectFeatureException(
                        dialect.displayName() + " does not support ON CONFLICT DO NOTHING");
            }
            sql.append(" ON CONFLICT");
            appendConflictTarget(conflict.target());
            sql.append(" DO NOTHING");
            return;
        }

        if (conflict.kind() == ConflictClause.Kind.ON_CONFLICT_DO_UPDATE) {
            if (style != DialectCapabilities.ConflictStyle.ON_CONFLICT) {
                throw new UnsupportedDialectFeatureException(
                        dialect.displayName()
                                + " uses ON DUPLICATE KEY UPDATE instead of ON CONFLICT");
            }
            if (dialect.capabilities().conflictUpdateRequiresTarget()
                    && conflict.target().isEmpty()) {
                throw new UnsupportedDialectFeatureException(
                        dialect.displayName()
                                + " requires an explicit conflict target for an update");
            }
            sql.append(" ON CONFLICT");
            appendConflictTarget(conflict.target());
            sql.append(" DO UPDATE SET ");
        } else {
            if (style != DialectCapabilities.ConflictStyle.ON_DUPLICATE_KEY) {
                throw new UnsupportedDialectFeatureException(
                        dialect.displayName() + " does not use ON DUPLICATE KEY UPDATE");
            }
            if (!conflict.target().isEmpty()) {
                throw new IllegalArgumentException(
                        dialect.displayName() + " does not support selecting a duplicate-key target");
            }
            if (conflict.where() != null) {
                throw new UnsupportedDialectFeatureException(
                        dialect.displayName()
                                + " does not support a WHERE clause on duplicate-key updates");
            }
            sql.append(" ON DUPLICATE KEY UPDATE ");
        }

        appendConflictAssignments(conflict.assignments());
        if (conflict.where() != null) {
            sql.append(" WHERE ");
            conflictUpdateContext = true;
            try {
                appendCondition(conflict.where());
            } finally {
                conflictUpdateContext = false;
            }
        }
    }

    private void appendConflictTarget(List<Column<?>> target) {
        if (target.isEmpty()) {
            return;
        }
        sql.append(" (");
        for (int index = 0; index < target.size(); index++) {
            if (index > 0) {
                sql.append(", ");
            }
            Column<?> column = target.get(index);
            requireColumnTable(column);
            sql.append(quote(column.name()));
        }
        sql.append(')');
    }

    private void appendConflictAssignments(List<Assignment<?>> assignments) {
        if (assignments.isEmpty()) {
            throw new IllegalArgumentException(
                    "A conflict update must contain at least one assignment");
        }
        conflictUpdateContext = true;
        try {
            for (int index = 0; index < assignments.size(); index++) {
                if (index > 0) {
                    sql.append(", ");
                }
                Assignment<?> assignment = assignments.get(index);
                requireColumnTable(assignment.column());
                sql.append(quote(assignment.column().name())).append(" = ");
                appendExpression(
                        assignment.value(), assignment.column().sqlType(), assignment.column());
            }
        } finally {
            conflictUpdateContext = false;
        }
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
