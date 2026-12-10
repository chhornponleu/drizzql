package dev.drizzql.schema;

import dev.drizzql.query.Condition;
import dev.drizzql.query.Expression;
import dev.drizzql.query.Literal;

public final class StringColumn extends ComparableColumn<String> {
    StringColumn(Table table, String name, SqlType sqlType, boolean nullable) {
        super(table, name, String.class, sqlType, nullable);
    }

    public Condition like(String pattern) {
        return Condition.like(this, Literal.of(pattern, String.class));
    }

    public Condition like(Expression<String> pattern) {
        return Condition.like(this, pattern);
    }

    @Override
    StringColumn rebind(Table target) {
        return new StringColumn(target, name(), sqlType(), nullable());
    }
}
