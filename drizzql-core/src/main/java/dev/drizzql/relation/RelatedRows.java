package dev.drizzql.relation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

public final class RelatedRows<R, C> {
    private final List<R> roots;
    private final Function<R, RowKey> rootKey;
    private final Map<RowKey, List<C>> childrenByKey;
    private final Relationship.Cardinality cardinality;

    RelatedRows(
            List<R> roots,
            Function<R, RowKey> rootKey,
            Map<RowKey, List<C>> childrenByKey,
            Relationship.Cardinality cardinality) {
        this.roots = List.copyOf(roots);
        this.rootKey = Objects.requireNonNull(rootKey, "rootKey");
        Map<RowKey, List<C>> copy = new LinkedHashMap<>();
        childrenByKey.forEach((key, values) -> copy.put(key, List.copyOf(values)));
        this.childrenByKey = Map.copyOf(copy);
        this.cardinality = Objects.requireNonNull(cardinality, "cardinality");
    }

    public List<R> roots() {
        return roots;
    }

    public List<C> children(R root) {
        RowKey key = rootKey.apply(root);
        if (key == null || key.containsNull()) {
            return List.of();
        }
        return childrenByKey.getOrDefault(key, List.of());
    }

    public Optional<C> one(R root) {
        List<C> children = children(root);
        if (children.size() > 1) {
            throw new IllegalStateException("Many-to-one relationship returned " + children.size() + " rows");
        }
        return children.stream().findFirst();
    }

    public <A> List<A> assemble(BiFunction<R, List<C>, A> assembler) {
        Objects.requireNonNull(assembler, "assembler");
        List<A> assembled = new ArrayList<>(roots.size());
        for (R root : roots) {
            assembled.add(assembler.apply(root, children(root)));
        }
        return List.copyOf(assembled);
    }

    public Relationship.Cardinality cardinality() {
        return cardinality;
    }
}
