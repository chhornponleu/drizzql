package dev.drizzql.relation;

import dev.drizzql.query.Select;
import dev.drizzql.jdbc.Records;
import dev.drizzql.jdbc.RowMapper;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Consumer;

public final class RelationQuery<R> {
    private final RelationLoader loader;
    private final Select rootQuery;
    private final RowMapper<R> rootMapper;
    private final Class<R> rootClass;
    private final List<RelationEdge<R, ?>> relations = new ArrayList<>();

    RelationQuery(RelationLoader loader, Select rootQuery, Class<R> rootClass) {
        this.loader = Objects.requireNonNull(loader, "loader");
        this.rootQuery = Objects.requireNonNull(rootQuery, "rootQuery");
        this.rootClass = Objects.requireNonNull(rootClass, "rootClass");
        this.rootMapper = Records.mapper(rootClass);
    }

    RelationQuery(RelationLoader loader, Select rootQuery, RowMapper<R> rootMapper) {
        this.loader = Objects.requireNonNull(loader, "loader");
        this.rootQuery = Objects.requireNonNull(rootQuery, "rootQuery");
        this.rootMapper = Objects.requireNonNull(rootMapper, "rootMapper");
        this.rootClass = null;
    }

    public <C> RelationEdge<R, C> with(
            Relationship relationship,
            Select childQuery,
            Class<C> childClass) {
        if (rootClass == null) {
            throw new IllegalStateException(
                    "A custom root mapper requires an explicit root-key function");
        }
        return with(
                relationship,
                RecordKeyExtractor.forColumns(rootClass, relationship.sourceKey()),
                childQuery,
                childClass);
    }

    public <C> RelationEdge<R, C> with(
            Relationship relationship,
            Function<R, RowKey> rootKey,
            Select childQuery,
            Class<C> childClass) {
        RelationEdge<R, C> edge = new RelationEdge<>(
                loader,
                relationship,
                rootKey,
                childQuery,
                childClass);
        relations.add(edge);
        return edge;
    }

    public <C> RelationEdge<R, C> with(
            Relationship relationship,
            Function<R, RowKey> rootKey,
            Select childQuery,
            RowMapper<C> childMapper,
            Class<C> childClass,
            RelationDescriptor<R, C> descriptor) {
        RelationEdge<R, C> edge = new RelationEdge<>(
                loader,
                relationship,
                rootKey,
                childQuery,
                Objects.requireNonNull(childMapper, "childMapper"),
                Objects.requireNonNull(childClass, "childClass"),
                Objects.requireNonNull(descriptor, "descriptor"));
        relations.add(edge);
        return edge;
    }

    public <C> RelationQuery<R> with(Relation<R, C> relation) {
        return with(relation, edge -> {});
    }

    public <C> RelationQuery<R> with(Relation<R, C> relation, Consumer<RelationEdge<R, C>> nested) {
        Objects.requireNonNull(relation, "relation");
        Objects.requireNonNull(nested, "nested");
        if (rootClass == null) {
            throw new IllegalStateException(
                    "A custom root mapper requires a repository relation or explicit key function");
        }
        Relationship relationship = relation.relationship();
        if (relationship.sourceKey().table() != rootQuery.table()) {
            throw new IllegalArgumentException("The relation source must belong to the root query's table reference");
        }
        RelationEdge<R, C> edge = new RelationEdge<>(loader, relationship,
                RecordKeyExtractor.forColumns(rootClass, relationship.sourceKey()),
                relation.query(relationship), relation.targetClass(), relation);
        nested.accept(edge);
        relations.add(edge);
        return this;
    }

    public RelationResult<R> fetch() {
        List<R> roots = loader.loadRoots(rootQuery, rootMapper);
        IdentityHashMap<RelationEdge<?, ?>, RelatedRows<?, ?>> loaded = new IdentityHashMap<>();
        for (RelationEdge<R, ?> relation : relations) {
            relation.fetch(roots, loaded);
        }
        return new RelationResult<>(roots, loaded);
    }
}
