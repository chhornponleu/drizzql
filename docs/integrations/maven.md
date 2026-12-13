---
layout: docs
title: Maven
description: Maven coordinates for Drizzql core, Spring Boot, SchemaKit, and the pinned JDBC drivers.
permalink: /integrations/maven/
status: supported
toc: true
---

Drizzql requires Java 21. The repository's current module version is
`0.1.0-SNAPSHOT`.

## Core

```xml
<properties>
  <maven.compiler.release>21</maven.compiler.release>
  <drizzql.version>0.1.0-SNAPSHOT</drizzql.version>
</properties>

<dependency>
  <groupId>dev.drizzql</groupId>
  <artifactId>drizzql-core</artifactId>
  <version>${drizzql.version}</version>
</dependency>
```

## Supported JDBC driver

Choose the driver that matches the configured dialect:

```xml
<!-- PostgreSQL -->
<dependency>
  <groupId>org.postgresql</groupId>
  <artifactId>postgresql</artifactId>
  <version>42.7.5</version>
  <scope>runtime</scope>
</dependency>

<!-- MySQL 8.4 -->
<dependency>
  <groupId>com.mysql</groupId>
  <artifactId>mysql-connector-j</artifactId>
  <version>9.2.0</version>
  <scope>runtime</scope>
</dependency>

<!-- SQLite -->
<dependency>
  <groupId>org.xerial</groupId>
  <artifactId>sqlite-jdbc</artifactId>
  <version>3.49.1.0</version>
  <scope>runtime</scope>
</dependency>
```

Application code that imports a driver-specific `DataSource`, such as the
SQLite demo, must make that driver a compile-scope dependency instead of
runtime-only.

## Spring Boot

The starter replaces the need to depend on core directly:

```xml
<dependency>
  <groupId>dev.drizzql</groupId>
  <artifactId>drizzql-spring-boot-starter</artifactId>
  <version>${drizzql.version}</version>
</dependency>

<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-jdbc</artifactId>
</dependency>
```

Manage Spring dependencies with the Spring Boot version selected by the
application. The Drizzql source tree tests with Spring Boot `3.4.4`.

## SchemaKit

Add the kit only to a build or migration utility that uses schema generation or
drift checks:

```xml
<dependency>
  <groupId>dev.drizzql</groupId>
  <artifactId>drizzql-kit</artifactId>
  <version>${drizzql.version}</version>
</dependency>
```

`drizzql-kit` includes core transitively. Flyway is not included by the kit and
must be selected separately when it is the migration runner.

## Standard coordinates and local snapshots

The standard coordinates are `dev.drizzql:<artifact>:<version>`. The repository
does not contain a publishing configuration or repository URL that proves the
current snapshot is publicly resolvable.

For a source checkout, install modules to the local Maven repository:

```bash
./mvnw install -DskipTests
```

Then the quickstart or an external Maven project can resolve the snapshot from
the normal local repository. Replace `0.1.0-SNAPSHOT` with the version published
by your organization for production use.

## Verify a build

```bash
./mvnw test
./mvnw -Pcompatibility -pl drizzql-tests,drizzql-demo-spring -am verify
```

The parent enforces Maven 3.9.0 or newer and Java 21.
