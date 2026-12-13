---
layout: landing
title: Drizzql documentation
description: Typed SQL builders, entity repositories, JDBC execution, and explicit relational loading for Java 21.
permalink: /
toc: false
---
<div class="landing__inner">
  <section class="hero">
    <div>
      <p class="hero__eyebrow">Java 21 · PostgreSQL · MySQL 8.4 · SQLite</p>
      <h1>Typed SQL for Java, without hiding SQL.</h1>
      <p class="hero__summary">
        Define typed schema, write entity-oriented repositories, execute through
        JDBC, and load related records explicitly. Drizzql keeps SQL shape,
        dialect behavior, and transaction boundaries visible.
      </p>
      <div class="hero__actions">
        <a class="button button--primary" href="{{ '/getting-started/quickstart/' | relative_url }}">Start building</a>
        <a class="button" href="{{ '/concepts/architecture/' | relative_url }}">Understand the architecture</a>
      </div>
      <div class="hero-proof">
        <span>Records and JavaBeans</span>
        <span>Typed binds</span>
        <span>Batched relation loading</span>
        <span>Spring transaction participation</span>
      </div>
    </div>
    <div class="hero__code">
      <pre><code class="language-java">final class TaskRepository
        extends DrizzqlRepository&lt;Task&gt; {
    TaskRepository(Drizzql db) {
        super(db, Schema.Tasks.TABLE);
    }
}

record Task(
        String tenantId,
        long id,
        long projectId,
        Long assigneeId,
        String title) {
}

Task created = tasks.insert(
        new Task("acme", 0, 42L, null, "Ship repository docs"))
        .returning();

List&lt;Task&gt; page = tasks.select()
        .where(Schema.Tasks.TITLE.like("Ship%"))
        .orderBy(Schema.Tasks.ID.asc())
        .limit(20)
        .list();
</code></pre>
    </div>
  </section>

  <section class="install-strip" aria-labelledby="install-heading">
    <h2 id="install-heading" class="sr-only">Install Drizzql</h2>
    <div class="code-tabs" data-code-tabs data-tabs-key="build-tool">
      <div role="tablist" aria-label="Build tool">
        <button role="tab" id="install-maven-tab" aria-selected="true" aria-controls="install-maven" data-tab="maven">Maven</button>
        <button role="tab" id="install-gradle-tab" aria-selected="false" aria-controls="install-gradle" data-tab="gradle" tabindex="-1">Gradle</button>
      </div>
      <div id="install-maven" role="tabpanel" aria-labelledby="install-maven-tab">
        <pre><code class="language-xml">&lt;dependency&gt;
  &lt;groupId&gt;dev.drizzql&lt;/groupId&gt;
  &lt;artifactId&gt;drizzql-core&lt;/artifactId&gt;
  &lt;version&gt;0.1.0-SNAPSHOT&lt;/version&gt;
&lt;/dependency&gt;
</code></pre>
      </div>
      <div id="install-gradle" role="tabpanel" aria-labelledby="install-gradle-tab" hidden>
        <pre><code class="language-kotlin">implementation("dev.drizzql:drizzql-core:0.1.0-SNAPSHOT")
</code></pre>
      </div>
    </div>
  </section>

  <aside class="callout callout--note">
    <strong class="callout__title">Snapshot artifact</strong>
    <div class="callout__content">
      <code>0.1.0-SNAPSHOT</code> is built from this checkout and is not assumed
      to be in Maven Central. Install staged artifacts with
      <code>./mvnw install</code>
      before compiling an external quickstart.
    </div>
  </aside>

  <section class="landing-section" aria-labelledby="path-heading">
    <div class="landing-section__heading">
      <h2 id="path-heading">Start with the right layer</h2>
      <p>Use repositories for domain CRUD. Drop to immutable query objects when you need explicit SQL shape, projections, or rendering.</p>
    </div>
    <div class="feature-grid">
      <article class="feature-card">
        <h3>Schema</h3>
        <p>Typed table/column metadata, ordered composite keys, aliases, generated/default fields, and relation descriptors.</p>
      </article>
      <article class="feature-card">
        <h3>Repository</h3>
        <p>Record or JavaBean mapping, CRUD terminals, batches, conflicts, generated keys, returning rows, and transaction scopes.</p>
      </article>
      <article class="feature-card">
        <h3>Query builder</h3>
        <p>Immutable select and mutation builders with typed assignments, filters, joins, ordering, pagination, and renderable SQL.</p>
      </article>
      <article class="feature-card">
        <h3>Relations</h3>
        <p>Explicit one-to-many, many-to-one, and many-to-many graphs with deduplicated, bind-budgeted loading.</p>
      </article>
      <article class="feature-card">
        <h3>JDBC execution</h3>
        <p>Connection ownership, rollback cleanup, savepoints, statement reuse, codecs, query logging, and result mapping.</p>
      </article>
      <article class="feature-card">
        <h3>Spring and migrations</h3>
        <p>Spring-managed transactions plus conservative schema generation, review items, and read-only drift checks.</p>
      </article>
    </div>
  </section>

  <section class="landing-section" aria-labelledby="learn-heading">
    <div class="landing-section__heading">
      <h2 id="learn-heading">Follow a complete Java path</h2>
      <p>Every guide uses the same tenant/project/task fixture and verifies Java, SQL, binds, and results separately.</p>
    </div>
    <div class="start-grid">
      <a class="start-card" href="{{ '/getting-started/overview/' | relative_url }}">
        <span class="start-card__index">01</span>
        <h3>Connect a database</h3>
        <p>Install a driver, create a DataSource, choose a dialect, and render the first typed query.</p>
      </a>
      <a class="start-card" href="{{ '/repositories/define-a-repository/' | relative_url }}">
        <span class="start-card__index">02</span>
        <h3>Build a repository</h3>
        <p>Map a record or JavaBean, insert a row, return it, and perform guarded updates and deletes.</p>
      </a>
      <a class="start-card" href="{{ '/relations/define-relationships/' | relative_url }}">
        <span class="start-card__index">03</span>
        <h3>Load a graph</h3>
        <p>Fetch projects, tasks, assignees, and members with explicit batched statements.</p>
      </a>
    </div>
  </section>

  <section class="landing-section" aria-labelledby="compat-heading">
    <div class="landing-section__heading">
      <h2 id="compat-heading">Know dialect behavior before execution</h2>
      <p>Generated keys, returning rows, conflict syntax, UUIDs, and JSONB are not interchangeable across databases.</p>
    </div>
    <div class="compatibility-panel">
      {% include components/dialect-matrix.html %}
    </div>
  </section>
</div>
