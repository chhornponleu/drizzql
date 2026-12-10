package dev.drizzql.schema;

import java.util.Objects;

public record ForeignKey(Key source, Key target) {
    public ForeignKey {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(target, "target");
        if (source.columns().size() != target.columns().size()) {
            throw new IllegalArgumentException("Foreign key source and target must have the same arity");
        }
    }
}
