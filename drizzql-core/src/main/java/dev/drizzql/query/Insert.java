package dev.drizzql.query;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialect;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class Insert {
    final Table table;
    final List<List<Assignment<?>>> rows;
    final List<Column<?>> returnedColumns;
    final Column<?> generatedKey;
    final ConflictClause conflict;

    private Insert(
            Table table,
            List<List<Assignment<?>>> rows,
            List<Column<?>> returnedColumns,
            Column<?> generatedKey,
            ConflictClause conflict) {
        this.table = Objects.requireNonNull(table, "table");
        this.rows = rows.stream().map(List::copyOf).toList();
        this.returnedColumns = List.copyOf(returnedColumns);
        this.generatedKey = generatedKey;
        this.conflict = conflict;
    }

    public static Insert into(Table table) {
        return new Insert(table, List.of(), List.of(), null, null);
    }

    public static InsertRow row() {
        return InsertRow.of();
    }

    public <T> Insert set(Column<T> column, T value) {
        return add(Assignment.of(column, value));
    }

    public <T> Insert set(Column<T> column, Expression<T> value) {
        return add(Assignment.of(column, value));
    }

    private Insert add(Assignment<?> assignment) {
        if (rows.size() > 1) {
            throw new IllegalStateException("Use values(...) for an insert with multiple rows");
        }
        List<Assignment<?>> next = new ArrayList<>(rows.isEmpty() ? List.of() : rows.getFirst());
        next.add(assignment);
        return new Insert(table, List.of(next), returnedColumns, generatedKey, conflict);
    }

    public Insert values(InsertRow... rows) {
        return values(List.of(Objects.requireNonNull(rows, "rows")));
    }

    public Insert values(List<InsertRow> values) {
        Objects.requireNonNull(values, "values");
        if (!rows.isEmpty()) {
            throw new IllegalStateException("Choose either set(...) or values(...) for an insert");
        }
        if (values.isEmpty()) {
            throw new IllegalArgumentException("An insert must contain at least one row");
        }
        List<List<Assignment<?>>> next = new ArrayList<>(values.size());
        for (InsertRow row : values) {
            if (Objects.requireNonNull(row, "row").assignments.isEmpty()) {
                throw new IllegalArgumentException("Every inserted row must contain an assignment");
            }
            next.add(row.assignments);
        }
        return new Insert(table, next, returnedColumns, generatedKey, conflict);
    }

    public Insert returning(Column<?>... columns) {
        List<Column<?>> next = new ArrayList<>(returnedColumns);
        next.addAll(List.of(Objects.requireNonNull(columns, "columns")));
        return new Insert(table, rows, next, generatedKey, conflict);
    }

    public Insert generatedKey(Column<?> column) {
        if (generatedKey != null) {
            throw new IllegalStateException("Only one generated-key operation is supported per insert");
        }
        return new Insert(table, rows, returnedColumns,
                Objects.requireNonNull(column, "column"), conflict);
    }

    public Insert onConflictDoNothing(Column<?>... target) {
        return withConflict(ConflictClause.doNothing(
                List.of(Objects.requireNonNull(target, "target"))));
    }

    public Insert onConflictDoNothing(Key target) {
        return onConflictDoNothing(
                Objects.requireNonNull(target, "target").columns().toArray(Column<?>[]::new));
    }

    public Insert onConflictDoUpdate(ConflictUpdate update) {
        return withConflict(ConflictClause.onConflictUpdate(
                Objects.requireNonNull(update, "update")));
    }

    public Insert onDuplicateKeyUpdate(ConflictUpdate update) {
        return withConflict(ConflictClause.onDuplicateKeyUpdate(
                Objects.requireNonNull(update, "update")));
    }

    private Insert withConflict(ConflictClause next) {
        if (conflict != null) {
            throw new IllegalStateException("Only one conflict action is supported per insert");
        }
        return new Insert(table, rows, returnedColumns, generatedKey, next);
    }

    public RenderedQuery render(Dialect dialect) {
        return SqlRenderer.render(this, dialect);
    }
}

record ConflictClause(
        Kind kind,
        List<Column<?>> target,
        List<Assignment<?>> assignments,
        Condition where) {
    enum Kind {
        ON_CONFLICT_DO_NOTHING,
        ON_CONFLICT_DO_UPDATE,
        ON_DUPLICATE_KEY_UPDATE
    }

    ConflictClause {
        target = List.copyOf(target);
        assignments = List.copyOf(assignments);
    }

    static ConflictClause doNothing(List<Column<?>> target) {
        return new ConflictClause(Kind.ON_CONFLICT_DO_NOTHING, target, List.of(), null);
    }

    static ConflictClause onConflictUpdate(ConflictUpdate update) {
        return new ConflictClause(
                Kind.ON_CONFLICT_DO_UPDATE,
                update.target,
                update.assignments,
                update.where);
    }

    static ConflictClause onDuplicateKeyUpdate(ConflictUpdate update) {
        return new ConflictClause(
                Kind.ON_DUPLICATE_KEY_UPDATE,
                update.target,
                update.assignments,
                update.where);
    }
}
