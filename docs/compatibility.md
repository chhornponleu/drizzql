---
layout: default
title: Compatibility
permalink: /compatibility/
---

# Compatibility matrix

| Engine | Pinned engine | JDBC driver | Default suite | Compatibility gate |
|---|---|---|---|---|
| SQLite | SQLite JDBC embedded engine | `org.xerial:sqlite-jdbc:3.49.1.0` | Core CRUD, codecs, transactions, relation TCK, and demo | Runs on every change |
| PostgreSQL | `postgres:17.12` Testcontainer | `org.postgresql:postgresql:42.7.5` | Renderer, CRUD, codec, transaction, relation, and Spring demo checks | `-Pcompatibility` |
| MySQL | `mysql:8.4.13` Testcontainer | `com.mysql:mysql-connector-j:9.2.0` | Renderer, CRUD, codec, transaction, and relation checks | `-Pcompatibility` |

The publish gate must run the compatibility profile. A database/driver pair is
listed as release-compatible only after the full shared TCK, relation TCK, and
demo checks pass for the pinned versions. Snapshot artifacts and this table do
not imply a published compatibility guarantee.
