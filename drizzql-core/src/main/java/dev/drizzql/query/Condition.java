package dev.drizzql.query;

import dev.drizzql.schema.Column;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

public abstract class Condition {
    private static final BooleanCondition TRUE = new BooleanCondition(true);
    private static final BooleanCondition FALSE = new BooleanCondition(false);

    Condition() {
    }

    public final Condition and(Condition other) {
        return new CompoundCondition(this, Objects.requireNonNull(other, "other"), BooleanOperator.AND);
    }

    public final Condition or(Condition other) {
        return new CompoundCondition(this, Objects.requireNonNull(other, "other"), BooleanOperator.OR);
    }

    public final Condition not() {
        return new NotCondition(this);
    }

    public static Condition truth(boolean value) {
        return value ? TRUE : FALSE;
    }

    static Condition eq(Expression<?> left, Expression<?> right) {
        return new ComparisonCondition(left, right, Operator.EQ);
    }

    static Condition notEq(Expression<?> left, Expression<?> right) {
        return new ComparisonCondition(left, right, Operator.NE);
    }

    public static Condition compare(Expression<?> left, Expression<?> right, Operator operator) {
        return new ComparisonCondition(Objects.requireNonNull(left, "left"),
                Objects.requireNonNull(right, "right"), Objects.requireNonNull(operator, "operator"));
    }

    public static Condition like(Expression<String> left, Expression<String> pattern) {
        return new LikeCondition(left, pattern);
    }

    public static Condition nullTest(Expression<?> expression, boolean isNull) {
        return new NullCondition(expression, isNull);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Condition columnEquals(Column<?> column, Object value) {
        Objects.requireNonNull(column, "column");
        if (value == null) {
            throw new IllegalArgumentException("A relation lookup key cannot contain SQL NULL");
        }
        Class javaType = column.javaType();
        if (!javaType.isInstance(value)) {
            throw new IllegalArgumentException("Key value " + value + " is not assignable to "
                    + javaType.getTypeName());
        }
        return eq((Expression) column, Literal.of(value, javaType));
    }

    public final int bindCount() {
        if (this instanceof ComparisonCondition comparison) {
            return comparison.right instanceof Literal<?> ? 1 : 0;
        }
        if (this instanceof LikeCondition like) {
            return like.pattern instanceof Literal<?> ? 1 : 0;
        }
        if (this instanceof InCondition in) {
            return in.values.size();
        }
        if (this instanceof CompoundCondition compound) {
            return compound.left.bindCount() + compound.right.bindCount();
        }
        if (this instanceof NotCondition not) {
            return not.condition.bindCount();
        }
        return 0;
    }

    static <T> Condition in(Expression<T> expression, Class<T> javaType, Collection<? extends T> values) {
        List<Literal<T>> literals = values.stream()
                .map(value -> Literal.of(value, javaType))
                .toList();
        return literals.isEmpty() ? FALSE : new InCondition(expression, literals);
    }

    enum BooleanOperator {
        AND,
        OR
    }

    public enum Operator {
        EQ("="),
        NE("<>"),
        LT("<"),
        LTE("<="),
        GT(">"),
        GTE(">=");

        private final String sql;

        Operator(String sql) {
            this.sql = sql;
        }

        String sql() {
            return sql;
        }
    }
}

final class ComparisonCondition extends Condition {
    final Expression<?> left;
    final Expression<?> right;
    final Operator operator;

    ComparisonCondition(Expression<?> left, Expression<?> right, Operator operator) {
        this.left = Objects.requireNonNull(left, "left");
        this.right = Objects.requireNonNull(right, "right");
        this.operator = Objects.requireNonNull(operator, "operator");
    }
}

final class LikeCondition extends Condition {
    final Expression<String> left;
    final Expression<String> pattern;

    LikeCondition(Expression<String> left, Expression<String> pattern) {
        this.left = Objects.requireNonNull(left, "left");
        this.pattern = Objects.requireNonNull(pattern, "pattern");
    }
}

final class NullCondition extends Condition {
    final Expression<?> expression;
    final boolean isNull;

    NullCondition(Expression<?> expression, boolean isNull) {
        this.expression = Objects.requireNonNull(expression, "expression");
        this.isNull = isNull;
    }
}

final class InCondition extends Condition {
    final Expression<?> expression;
    final List<? extends Literal<?>> values;

    InCondition(Expression<?> expression, List<? extends Literal<?>> values) {
        this.expression = Objects.requireNonNull(expression, "expression");
        this.values = List.copyOf(values);
    }
}

final class CompoundCondition extends Condition {
    final Condition left;
    final Condition right;
    final BooleanOperator operator;

    CompoundCondition(Condition left, Condition right, BooleanOperator operator) {
        this.left = left;
        this.right = right;
        this.operator = operator;
    }
}

final class NotCondition extends Condition {
    final Condition condition;

    NotCondition(Condition condition) {
        this.condition = condition;
    }
}

final class BooleanCondition extends Condition {
    final boolean value;

    BooleanCondition(boolean value) {
        this.value = value;
    }
}
