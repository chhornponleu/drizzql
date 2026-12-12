package dev.drizzql.relation;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class RelationResult<R> {
    private final List<R> roots;
    private final Map<RelationEdge<?, ?>, RelatedRows<?, ?>> loaded;

    RelationResult(List<R> roots, IdentityHashMap<RelationEdge<?, ?>, RelatedRows<?, ?>> loaded) {
        this.roots = List.copyOf(roots);
        this.loaded = Map.copyOf(loaded);
    }

    public List<R> roots() {
        return roots;
    }

    public <P, C> List<C> related(RelationEdge<P, C> relation, P parent) {
        RelatedRows<P, C> rows = rows(relation);
        return rows.children(Objects.requireNonNull(parent, "parent"));
    }

    public <P, C> Optional<C> one(RelationEdge<P, C> relation, P parent) {
        RelatedRows<P, C> rows = rows(relation);
        return rows.one(Objects.requireNonNull(parent, "parent"));
    }

    public <P, C> List<C> related(RelationDescriptor<P, C> relation, P parent) {
        return related(edge(relation), parent);
    }

    public <P, C> Optional<C> one(RelationDescriptor<P, C> relation, P parent) {
        return one(edge(relation), parent);
    }

    @SuppressWarnings("unchecked")
    private <P, C> RelationEdge<P, C> edge(RelationDescriptor<P, C> descriptor) {
        Objects.requireNonNull(descriptor, "relation");
        RelationEdge<?, ?> match = null;
        for (RelationEdge<?, ?> candidate : loaded.keySet()) {
            if (candidate.descriptor() == descriptor) {
                if (match != null) {
                    throw new IllegalArgumentException(
                            "The relation occurs more than once in this graph; use distinct descriptors or edge handles");
                }
                match = candidate;
            }
        }
        if (match == null) {
            throw new IllegalArgumentException("The relation does not belong to this fetched graph");
        }
        return (RelationEdge<P, C>) match;
    }

    @SuppressWarnings("unchecked")
    private <P, C> RelatedRows<P, C> rows(RelationEdge<P, C> relation) {
        RelatedRows<?, ?> rows = loaded.get(Objects.requireNonNull(relation, "relation"));
        if (rows == null) {
            throw new IllegalArgumentException("The relation does not belong to this fetched graph");
        }
        return (RelatedRows<P, C>) rows;
    }
}
