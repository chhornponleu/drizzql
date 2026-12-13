---
layout: docs
title: Installation
description: Add Drizzql and a supported JDBC driver to a Java 21 Maven project.
permalink: /getting-started/installation/
status: supported
toc: true
---

The Drizzql source checkout currently builds version
`0.1.1`. It targets Java 21 and is split into small Maven modules.

## Core dependency

Add `drizzql-core` and the JDBC driver for the database you run:

```xml
<properties>
  <drizzql.version>0.1.1</drizzql.version>
</properties>

<dependencies>
  <dependency>
    <groupId>io.github.chhornponleu</groupId>
    <artifactId>drizzql-core</artifactId>
    <version>${drizzql.version}</version>
  </dependency>

  <dependency>
    <groupId>org.xerial</groupId>
    <artifactId>sqlite-jdbc</artifactId>
    <version>3.49.1.0</version>
    <scope>runtime</scope>
  </dependency>
</dependencies>
```

Choose one driver for the deployment database. The current tested drivers are:

| Database | Maven driver | Pinned version |
|---|---|---:|
| PostgreSQL | `org.postgresql:postgresql` | 42.7.5 |
| MySQL 8.4 | `com.mysql:mysql-connector-j` | 9.2.0 |
| SQLite | `org.xerial:sqlite-jdbc` | 3.49.1.0 |

The version shown is not a claim that the artifact is published to a public
repository. From a source checkout, install it in the local Maven repository
before resolving it from another project:

```shell
./mvnw install -DskipTests
```

## Spring Boot

For Spring-managed transactions, replace the core dependency with the
starter and include Boot's JDBC support:

```xml
<dependencies>
  <dependency>
    <groupId>io.github.chhornponleu</groupId>
    <artifactId>drizzql-spring-boot-starter</artifactId>
    <version>${drizzql.version}</version>
  </dependency>

  <dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-jdbc</artifactId>
  </dependency>

  <dependency>
    <groupId>org.postgresql</groupId>
    <artifactId>postgresql</artifactId>
    <scope>runtime</scope>
  </dependency>
</dependencies>
```

The starter supplies the autoconfigured `Drizzql` bean when both a
`DataSource` and a `PlatformTransactionManager` exist. With the current parent
POM, the starter is built against Spring Boot 3.4.4.

Configure the selected dialect explicitly unless you intentionally rely on
JDBC metadata discovery:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/tasks
    username: app
    password: ${DATABASE_PASSWORD}

drizzql:
  dialect: postgresql
```

See [Database connection](database-connection.md) for multiple-data-source
selection and transaction participation.

## Optional schema tooling

The separate `drizzql-kit` module provides a reviewable migration plan and a
read-only schema-drift checker. It is not required by `drizzql-core`, and it
does not apply migrations.

```xml
<dependency>
  <groupId>io.github.chhornponleu</groupId>
  <artifactId>drizzql-kit</artifactId>
  <version>${drizzql.version}</version>
</dependency>
```

After dependency installation, declare the canonical
[tenant schema](../schema/tables-and-columns.md), or continue to
[Requirements and compatibility](requirements-and-compatibility.md).

