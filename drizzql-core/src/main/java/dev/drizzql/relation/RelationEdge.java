package dev.drizzql.relation;

import dev.drizzql.jdbc.Records;
import dev.drizzql.jdbc.RowMapper;
import dev.drizzql.query.Select;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Consumer;

public final class RelationEdge<P, C> {
    private final RelationLoader loader;
    private final Relationship relationship;
    private final Function<P, RowKey> parentKey;
    private final Select childQuery;
    private final Class<C> childClass;
    private final RowMapper<C> childMapper;
    private final RelationDescriptor<P, C> descriptor;
    private final List<RelationEdge<C, ?>> relations = new ArrayList<>();

    RelationEdge(
            RelationLoader loader,
            Relationship relationship,
            Function<P, RowKey> parentKey,
            Select childQuery,
            Class<C> childClass) {
        this(loader, relationship, parentKey, childQuery,
                Records.mapper(childClass), childClass, null);
    }

    RelationEdge(
            RelationLoader loader,
            Relationship relationship,
            Function<P, RowKey> parentKey,
            Select childQuery,
            Class<C> childClass,
            RelationDescriptor<P, C> descriptor) {
        this(loader, relationship, parentKey, childQuery,
                Records.mapper(childClass), childClass, descriptor);
    }

    RelationEdge(
            RelationLoader loader,
            Relationship relationship,
            Function<P, RowKey> parentKey,
            Select childQuery,
            RowMapper<C> childMapper,
            Class<C> childClass,
            RelationDescriptor<P, C> descriptor) {
        this.loader = Objects.requireNonNull(loader, "loader");
        this.relationship = Objects.requireNonNull(relationship, "relationship");
        this.parentKey = Objects.requireNonNull(parentKey, "parentKey");
        this.childQuery = Objects.requireNonNull(childQuery, "childQuery");
        this.childClass = Objects.requireNonNull(childClass, "childClass");
        this.childMapper = Objects.requireNonNull(childMapper, "childMapper");
        this.descriptor = descriptor;
    }

    public <N> RelationEdge<C, N> with(
            Relationship relationship,
            Select childQuery,
            Class<N> childClass) {
        return with(
                relationship,
                RecordKeyExtractor.forColumns(this.childClass, relationship.sourceKey()),
                childQuery,
                childClass);
    }

    public <N> RelationEdge<C, N> with(
            Relationship relationship,
            Function<C, RowKey> childKey,
            Select childQuery,
            Class<N> childClass) {
        RelationEdge<C, N> edge = new RelationEdge<>(
                loader,
                relationship,
                childKey,
                childQuery,
                childClass);
        relations.add(edge);
        return edge;
    }

    public <N> RelationEdge<C, N> with(
            Relationship relationship,
            Function<C, RowKey> childKey,
            Select childQuery,
            RowMapper<N> childMapper,
            Class<N> childClass,
            RelationDescriptor<C, N> descriptor) {
        RelationEdge<C, N> edge = new RelationEdge<>(
                loader,
                relationship,
                childKey,
                childQuery,
                Objects.requireNonNull(childMapper, "childMapper"),
                Objects.requireNonNull(childClass, "childClass"),
                Objects.requireNonNull(descriptor, "descriptor"));
        relations.add(edge);
        return edge;
    }

    public Class<C> childClass() {
        return childClass;
    }

    public <N> RelationEdge<P, C> with(Relation<C, N> relation) {
        return with(relation, edge -> {});
    }

    public <N> RelationEdge<P, C> with(Relation<C, N> relation, Consumer<RelationEdge<C, N>> nested) {
        Objects.requireNonNull(relation, "relation");
        Objects.requireNonNull(nested, "nested");
        Relationship next = relation.relationship();
        if (next.sourceKey().table() != childQuery.table()) {
            throw new IllegalArgumentException("The relation source must belong to the parent query's table reference");
        }
        RelationEdge<C, N> edge = new RelationEdge<>(loader, next,
                RecordKeyExtractor.forColumns(childClass, next.sourceKey()),
                relation.query(next), relation.targetClass(), relation);
        nested.accept(edge);
        relations.add(edge);
        return this;
    }

    RelationDescriptor<P, C> descriptor() {
        return descriptor;
    }

    void fetch(
            List<P> parents,
            Map<RelationEdge<?, ?>, RelatedRows<?, ?>> loaded) {
        RelatedRows<P, C> children = loader.load(
                relationship,
                parents,
                parentKey,
                childQuery,
                childMapper);
        loaded.put(this, children);
        List<C> childRows = parents.stream()
                .flatMap(parent -> children.children(parent).stream())
                .toList();
        for (RelationEdge<C, ?> relation : relations) {
            relation.fetch(childRows, loaded);
        }
    }
}
