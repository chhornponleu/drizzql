package dev.drizzql.repository;

import dev.drizzql.query.Condition;
import dev.drizzql.query.Expression;
import dev.drizzql.query.Ordering;
import dev.drizzql.query.Projection;
import dev.drizzql.query.Select;
import dev.drizzql.relation.RelationDescriptor;
import dev.drizzql.relation.RelationEdge;
import dev.drizzql.relation.RelationQuery;
import dev.drizzql.relation.Relationship;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class RepositoryRelation<P, C> implements RelationDescriptor<P, C> {
    private final Relationship relationship;
    private final RepositoryModel<C> childModel;
    private final Select childQuery;
    private final List<RepositoryRelation<C, ?>> nested;

    private RepositoryRelation(
            Relationship relationship,
            RepositoryModel<C> childModel,
            Select childQuery,
            List<RepositoryRelation<C, ?>> nested) {
        this.relationship = Objects.requireNonNull(relationship, "relationship");
        this.childModel = Objects.requireNonNull(childModel, "childModel");
        this.childQuery = Objects.requireNonNull(childQuery, "childQuery");
        this.nested = List.copyOf(nested);
        if (relationship.targetKey().table() != childModel.table()) {
            throw new IllegalArgumentException(
                    "Relationship target key must belong to target repository table "
                            + childModel.table().name());
        }
    }

    public static <P, C> RepositoryRelation<P, C> of(
            Class<P> parentClass, Relationship relationship, Class<C> childClass) {
        Objects.requireNonNull(parentClass, "parentClass");
        Relationship checkedRelationship = Objects.requireNonNull(
                relationship, "relationship");
        RepositoryMapping<C> mapping = RepositoryMapping.of(
                Objects.requireNonNull(childClass, "childClass"),
                checkedRelationship.targetKey().table());
        return fromMapping(checkedRelationship, mapping);
    }

    private static <P, C> RepositoryRelation<P, C> fromMapping(
            Relationship relationship, RepositoryMapping<C> mapping) {
        Objects.requireNonNull(relationship, "relationship");
        return new RepositoryRelation<>(
                relationship,
                RepositoryModel.create(mapping),
                Select.from(relationship.targetKey().table()),
                List.of());
    }

    public static <P, C> RepositoryRelation<P, C> of(
            Class<P> parentClass, Relationship relationship, RepositoryMapping<C> mapping) {
        Objects.requireNonNull(parentClass, "parentClass");
        return fromMapping(
                Objects.requireNonNull(relationship, "relationship"),
                Objects.requireNonNull(mapping, "mapping"));
    }

    public RepositoryRelation<P, C> select(Expression<?>... expressions) {
        return new RepositoryRelation<>(relationship, childModel,
                childQuery.select(Objects.requireNonNull(expressions, "expressions")), nested);
    }

    public RepositoryRelation<P, C> select(Projection<?>... projections) {
        return new RepositoryRelation<>(relationship, childModel,
                childQuery.select(Objects.requireNonNull(projections, "projections")), nested);
    }

    public RepositoryRelation<P, C> where(Condition condition) {
        return new RepositoryRelation<>(relationship, childModel,
                childQuery.where(Objects.requireNonNull(condition, "condition")), nested);
    }

    public RepositoryRelation<P, C> andWhere(Condition condition) {
        return new RepositoryRelation<>(relationship, childModel,
                childQuery.andWhere(Objects.requireNonNull(condition, "condition")), nested);
    }

    public RepositoryRelation<P, C> orderBy(Ordering... orderings) {
        return new RepositoryRelation<>(relationship, childModel,
                childQuery.orderBy(Objects.requireNonNull(orderings, "orderings")), nested);
    }

    public <N> RepositoryRelation<P, C> with(RepositoryRelation<C, N> relation) {
        List<RepositoryRelation<C, ?>> next = new ArrayList<>(nested);
        next.add(Objects.requireNonNull(relation, "relation"));
        return new RepositoryRelation<>(relationship, childModel, childQuery, next);
    }

    void addTo(RelationQuery<P> query, RepositoryModel<P> parentModel) {
        RelationEdge<P, C> edge = query.with(
                relationship,
                parentModel.keyExtractor(relationship.sourceKey()),
                childModel.select(childQuery),
                childModel.mapper(),
                childModel.entityClass(),
                this);
        attachNested(edge);
    }

    void attachTo(RelationEdge<?, P> parent, RepositoryModel<P> parentModel) {
        RelationEdge<P, C> edge = parent.with(
                relationship,
                parentModel.keyExtractor(relationship.sourceKey()),
                childModel.select(childQuery),
                childModel.mapper(),
                childModel.entityClass(),
                this);
        attachNested(edge);
    }

    private void attachNested(RelationEdge<P, C> edge) {
        for (RepositoryRelation<C, ?> relation : nested) {
            relation.attachTo(edge, childModel);
        }
    }
}
