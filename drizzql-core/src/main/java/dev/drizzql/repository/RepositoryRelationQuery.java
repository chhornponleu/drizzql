package dev.drizzql.repository;

import dev.drizzql.query.Select;
import dev.drizzql.relation.RelationQuery;
import dev.drizzql.relation.RelationResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class RepositoryRelationQuery<T> {
    private final RepositoryExecutor executor;
    private final RepositoryModel<T> model;
    private final Select rootQuery;
    private final List<RepositoryRelation<T, ?>> relations;

    RepositoryRelationQuery(
            RepositoryExecutor executor,
            RepositoryModel<T> model,
            Select rootQuery,
            RepositoryRelation<T, ?> relation) {
        this(executor, model, rootQuery, List.of(
                Objects.requireNonNull(relation, "relation")));
    }

    private RepositoryRelationQuery(
            RepositoryExecutor executor,
            RepositoryModel<T> model,
            Select rootQuery,
            List<RepositoryRelation<T, ?>> relations) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.model = Objects.requireNonNull(model, "model");
        this.rootQuery = Objects.requireNonNull(rootQuery, "rootQuery");
        this.relations = List.copyOf(relations);
    }

    public <C> RepositoryRelationQuery<T> with(RepositoryRelation<T, C> relation) {
        List<RepositoryRelation<T, ?>> next = new ArrayList<>(relations);
        next.add(Objects.requireNonNull(relation, "relation"));
        return new RepositoryRelationQuery<>(executor, model, rootQuery, next);
    }

    public RelationResult<T> fetch() {
        RelationQuery<T> query = executor.query(
                model.select(rootQuery), model.mapper());
        for (RepositoryRelation<T, ?> relation : relations) {
            relation.addTo(query, model);
        }
        return query.fetch();
    }
}
