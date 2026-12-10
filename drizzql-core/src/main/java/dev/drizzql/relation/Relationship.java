package dev.drizzql.relation;

import dev.drizzql.schema.Key;
import java.util.Objects;

public final class Relationship {
    private final Cardinality cardinality;
    private final Key sourceKey;
    private final Key targetKey;
    private final Key junctionSourceKey;
    private final Key junctionTargetKey;

    private Relationship(
            Cardinality cardinality,
            Key sourceKey,
            Key targetKey,
            Key junctionSourceKey,
            Key junctionTargetKey) {
        this.cardinality = Objects.requireNonNull(cardinality, "cardinality");
        this.sourceKey = Objects.requireNonNull(sourceKey, "sourceKey");
        this.targetKey = Objects.requireNonNull(targetKey, "targetKey");
        if (sourceKey.columns().size() != targetKey.columns().size()) {
            throw new IllegalArgumentException("Source and target key arity must match");
        }
        if (cardinality == Cardinality.MANY_TO_MANY) {
            this.junctionSourceKey = Objects.requireNonNull(junctionSourceKey, "junctionSourceKey");
            this.junctionTargetKey = Objects.requireNonNull(junctionTargetKey, "junctionTargetKey");
            if (junctionSourceKey.columns().size() != sourceKey.columns().size()
                    || junctionTargetKey.columns().size() != targetKey.columns().size()) {
                throw new IllegalArgumentException("Junction keys must match source and target key arity");
            }
            if (junctionSourceKey.table() != junctionTargetKey.table()) {
                throw new IllegalArgumentException("Junction source and target keys must belong to one table");
            }
        } else {
            if (junctionSourceKey != null || junctionTargetKey != null) {
                throw new IllegalArgumentException("Only many-to-many relationships use junction keys");
            }
            this.junctionSourceKey = null;
            this.junctionTargetKey = null;
        }
    }

    public static Relationship oneToMany(Key sourceKey, Key targetForeignKey) {
        return new Relationship(Cardinality.ONE_TO_MANY, sourceKey, targetForeignKey, null, null);
    }

    public static Relationship manyToOne(Key sourceForeignKey, Key targetKey) {
        return new Relationship(Cardinality.MANY_TO_ONE, sourceForeignKey, targetKey, null, null);
    }

    public static Relationship manyToMany(
            Key sourceKey,
            Key junctionSourceKey,
            Key junctionTargetKey,
            Key targetKey) {
        return new Relationship(
                Cardinality.MANY_TO_MANY,
                sourceKey,
                targetKey,
                junctionSourceKey,
                junctionTargetKey);
    }

    public Cardinality cardinality() {
        return cardinality;
    }

    public Key sourceKey() {
        return sourceKey;
    }

    public Key targetKey() {
        return targetKey;
    }

    public Key junctionSourceKey() {
        return junctionSourceKey;
    }

    public Key junctionTargetKey() {
        return junctionTargetKey;
    }

    public enum Cardinality {
        ONE_TO_MANY,
        MANY_TO_ONE,
        MANY_TO_MANY
    }
}
