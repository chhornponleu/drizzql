---
layout: docs
title: Limitations
description: Current boundaries of explicit relational loading.
permalink: /relations/limitations/
status: limited
toc: true
---

## Loading model

Relations are explicit, batched, and eager:

- no lazy loading or entity proxies;
- no persistence context or identity map;
- no automatic mutation of records or Beans;
- no implicit relation discovery from Java properties or SQL constraints.

Build all requested edges before calling `fetch()`. The returned
`RelationResult` is a graph index for application assembly, not a managed
entity graph.

## Shape limitations

| Capability | Current status |
|---|---|
| one-to-many | supported |
| many-to-one | supported |
| many-to-many | supported |
| dedicated one-to-one | unsupported |
| nested/sibling edges | supported |
| per-child `limit`/`offset` | unsupported |
| lazy relation access | unsupported |
| dirty tracking on related entities | unsupported |

`RelationLoader` rejects pagination on a child `Select`. Page roots with a
stable, unique order and assemble the full children for those roots.

A dedicated one-to-one descriptor is absent. Use a database-unique many-to-one
key and `one(...)` if the domain guarantees zero or one target.

## Projection and SQL boundaries

Child queries use the same supported `Select` features as normal queries. They
do not add:

- `DISTINCT`;
- aggregation, group-by, or having;
- subqueries, raw SQL, or arbitrary fragments;
- set operations.

Joined SQL results remain rows; they are not automatically split into parent
objects. Relation loading is the supported parent/child assembly path.

Repository target projections must still provide every column the mapped
record or Bean expects. Repeated use of the same `RelationDescriptor` in one
graph makes descriptor-based result lookup ambiguous; retain and use distinct
descriptors or the returned `RelationEdge` handles.

## Transaction and snapshot boundaries

A relation fetch does not open a transaction by itself. Root and child queries
use one connection when the repository is scoped with `using(tx)` or when a
framework transaction is active. Choose an isolation level at the transaction
boundary if a stable cross-statement snapshot is required.
