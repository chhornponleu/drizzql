package dev.drizzql.schema;

import dev.drizzql.query.Condition;
import dev.drizzql.query.Expression;
import dev.drizzql.query.Literal;

public class ComparableColumn<T extends Comparable<T>> extends Column<T> {
    ComparableColumn(Table table, String name, Class<T> javaType, SqlType sqlType, boolean nullable) {
        super(table, name, javaType, sqlType, nullable);
    }

    public Condition lt(T value) {
        return Condition.compare(this, Literal.of(value, javaType()), Condition.Operator.LT);
    }

    public Condition lt(Expression<T> other) {
        return Condition.compare(this, other, Condition.Operator.LT);
    }

    public Condition lte(T value) {
        return Condition.compare(this, Literal.of(value, javaType()), Condition.Operator.LTE);
    }

    public Condition gt(T value) {
        return Condition.compare(this, Literal.of(value, javaType()), Condition.Operator.GT);
    }

    public Condition gte(T value) {
        return Condition.compare(this, Literal.of(value, javaType()), Condition.Operator.GTE);
    }

    @Override
    ComparableColumn<T> rebind(Table target) {
        return new ComparableColumn<>(target, name(), javaType(), sqlType(), nullable());
    }
}
