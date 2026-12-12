package dev.drizzql.relation;

import dev.drizzql.query.Select;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A typed, lazily resolved relationship and its default target projection.
 */
public final class Relation<P, C> implements RelationDescriptor<P, C> {
    private final Supplier<Relationship> relationship;
    private final Supplier<Select> query;
    private final Class<C> targetClass;

    private Relation(Supplier<Relationship> relationship, Supplier<Select> query, Class<C> targetClass) {
        this.relationship = Objects.requireNonNull(relationship, "relationship");
        this.query = query;
        this.targetClass = Objects.requireNonNull(targetClass, "targetClass");
    }

    public static <P, C> Relation<P, C> of(
            Supplier<Relationship> relationship, Supplier<Select> query, Class<C> targetClass) {
        return new Relation<>(relationship, Objects.requireNonNull(query, "query"), targetClass);
    }

    public static <P, C> Relation<P, C> of(Supplier<Relationship> relationship, Class<C> targetClass) {
        Objects.requireNonNull(relationship, "relationship");
        return new Relation<>(relationship, null, targetClass);
    }

    Relationship relationship() {
        return Objects.requireNonNull(relationship.get(), "relationship supplier returned null");
    }

    Select query(Relationship resolved) {
        return query == null ? RecordProjection.select(resolved.targetKey().table(), targetClass)
                : Objects.requireNonNull(query.get(), "query supplier returned null");
    }

    Class<C> targetClass() {
        return targetClass;
    }
}
