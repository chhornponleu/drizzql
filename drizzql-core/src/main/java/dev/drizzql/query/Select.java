package dev.drizzql.query;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialect;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class Select {
    final Table table;
    final List<Projection<?>> projections;
    final List<Join> joins;
    final Condition where;
    final List<Ordering> orderings;
    final Long limit;
    final Long offset;

    private Select(
            Table table,
            List<Projection<?>> projections,
            List<Join> joins,
            Condition where,
            List<Ordering> orderings,
            Long limit,
            Long offset) {
        this.table = Objects.requireNonNull(table, "table");
        this.projections = List.copyOf(projections);
        this.joins = List.copyOf(joins);
        this.where = where;
        this.orderings = List.copyOf(orderings);
        this.limit = limit;
        this.offset = offset;
    }

    public static Select from(Table table) {
        return new Select(table, List.of(), List.of(), null, List.of(), null, null);
    }

    public List<Projection<?>> projections() {
        return projections;
    }

    public Table table() {
        return table;
    }

    public List<Join> joins() {
        return joins;
    }

    public Condition where() {
        return where;
    }

    public List<Ordering> orderings() {
        return orderings;
    }

    public boolean hasPagination() {
        return limit != null || offset != null;
    }

    public Select select(Expression<?>... expressions) {
        Objects.requireNonNull(expressions, "expressions");
        List<Projection<?>> next = new ArrayList<>(projections);
        for (Expression<?> expression : expressions) {
            next.add(Projection.of(expression));
        }
        return new Select(table, next, joins, where, orderings, limit, offset);
    }

    public Select select(Projection<?>... projections) {
        Objects.requireNonNull(projections, "projections");
        List<Projection<?>> next = new ArrayList<>(this.projections);
        next.addAll(List.of(projections));
        return new Select(table, next, joins, where, orderings, limit, offset);
    }

    public Select selectAll() {
        List<Projection<?>> next = new ArrayList<>();
        for (Column<?> column : table.columns()) {
            next.add(Projection.of(column));
        }
        return new Select(table, next, joins, where, orderings, limit, offset);
    }

    public Select innerJoin(Table joined, Condition on) {
        return join(new Join(Join.Type.INNER, joined, on));
    }

    public Select leftJoin(Table joined, Condition on) {
        return join(new Join(Join.Type.LEFT, joined, on));
    }

    public Select rightJoin(Table joined, Condition on) {
        return join(new Join(Join.Type.RIGHT, joined, on));
    }

    public Select fullJoin(Table joined, Condition on) {
        return join(new Join(Join.Type.FULL, joined, on));
    }

    private Select join(Join join) {
        List<Join> next = new ArrayList<>(joins);
        next.add(join);
        return new Select(table, projections, next, where, orderings, limit, offset);
    }

    public Select where(Condition condition) {
        return new Select(table, projections, joins, Objects.requireNonNull(condition, "condition"),
                orderings, limit, offset);
    }

    public Select andWhere(Condition condition) {
        Objects.requireNonNull(condition, "condition");
        return where(where == null ? condition : where.and(condition));
    }

    public Select selectMissing(Expression<?>... expressions) {
        List<Expression<?>> missing = new ArrayList<>();
        for (Expression<?> expression : Objects.requireNonNull(expressions, "expressions")) {
            boolean present = projections.stream()
                    .anyMatch(projection -> projection.expression() == expression);
            if (!present) {
                missing.add(expression);
            }
        }
        if (missing.isEmpty()) {
            return this;
        }
        List<Projection<?>> next = new ArrayList<>(projections);
        missing.forEach(expression -> next.add(Projection.of(expression)));
        return new Select(table, next, joins, where, orderings, limit, offset);
    }

    public Select selectMissingAs(String aliasPrefix, Expression<?>... expressions) {
        Objects.requireNonNull(aliasPrefix, "aliasPrefix");
        if (aliasPrefix.isBlank()) {
            throw new IllegalArgumentException("aliasPrefix must not be blank");
        }
        List<Projection<?>> next = new ArrayList<>(projections);
        int aliasesAdded = 0;
        for (Expression<?> expression : Objects.requireNonNull(expressions, "expressions")) {
            boolean present = projections.stream()
                    .anyMatch(projection -> projection.expression() == expression);
            if (!present) {
                next.add(new Projection<>(expression, aliasPrefix + aliasesAdded++));
            }
        }
        return new Select(table, next, joins, where, orderings, limit, offset);
    }

    public Select orderBy(Ordering... nextOrderings) {
        List<Ordering> next = new ArrayList<>(orderings);
        next.addAll(List.of(Objects.requireNonNull(nextOrderings, "nextOrderings")));
        return new Select(table, projections, joins, where, next, limit, offset);
    }

    public Select limit(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("limit must not be negative");
        }
        return new Select(table, projections, joins, where, orderings, value, offset);
    }

    public Select offset(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("offset must not be negative");
        }
        return new Select(table, projections, joins, where, orderings, limit, value);
    }

    public RenderedQuery render(Dialect dialect) {
        return SqlRenderer.render(this, dialect);
    }
}
