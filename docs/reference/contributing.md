---
layout: docs
title: Contributing to the docs
description: Add or update Drizzql documentation without changing shared layouts or duplicating navigation.
permalink: /reference/contributing/
status: supported
toc: true
---

The documentation site is generated with Jekyll and enhanced with small
vanilla JavaScript modules. Content stays in Markdown; shared behavior stays in
layouts, includes, data, Sass, and JavaScript.

## Prerequisites

- Java 21 for compile-tested examples;
- Ruby and Bundler for Jekyll;
- Node.js for Pagefind and browser smoke tests.

Install the documentation toolchain:

```bash
cd docs
BUNDLE_PATH=vendor/bundle bundle install
npm ci
```

## Build locally

```bash
cd docs
BUNDLE_PATH=vendor/bundle bundle exec jekyll build
npm run index
```

Serve the result from the repository root:

```bash
cd docs
BUNDLE_PATH=vendor/bundle bundle exec jekyll serve \
  --baseurl /drizzql \
  --skip-initial-build \
  --no-watch
```

## Add a page

1. Choose the existing navigation group that matches the reader's task.
2. Add one Markdown file with a unique `permalink`.
3. Add the page URL to `docs/_data/navigation.yml`.
4. Use `layout: docs`, `title`, `description`, `status`, and `toc`.
5. Link to a canonical source or existing feature page instead of duplicating
   long explanations.
6. Add a compile-tested fixture when a Java example represents a real API path.

Example frontmatter:

```yaml
---
layout: docs
title: Select and find
description: Read repository entities and explicit projections.
permalink: /repositories/select-and-find/
status: supported
toc: true
---
```

Allowed status values are:

- `supported`;
- `limited`;
- `unsupported`;
- `deprecated`;
- `planned`.

Do not use `planned` without an approved project roadmap item.

## Use shared components

Use the existing components for:

- availability: `components/status-badge.html`;
- dialect comparison: `components/dialect-matrix.html`;
- feature inventory: `components/feature-matrix.html`;
- page actions and previous/next navigation;
- callouts and tabbed code.

Prefer a small Markdown page plus data in `_data/` over custom HTML in many
documents.

## Validate a change

```bash
cd docs
BUNDLE_PATH=vendor/bundle bundle exec jekyll build
npm run index
cd ..
ruby scripts/docs/validate_navigation.rb
python3 scripts/docs/validate_site_links.py
cd docs
npm run test:ui
cd ..
./mvnw -pl drizzql-core -am -DskipTests install
./mvnw -f docs/examples/pom.xml test
```

The UI suite checks keyboard search, mobile navigation, tabs, theme changes,
responsive overflow, and representative accessibility rules.

## Preserve legacy routes

When a page moves, keep its old URL as a small `layout: redirect` page. Do not
delete a published `/usage/...` route during ordinary content maintenance.

## Source of truth

Documentation examples, feature status, and dialect claims must match
`drizzql-core`, the Spring starter, `drizzql-kit`, compatibility tests, and
demo code. When prose and source disagree, fix the prose rather than modifying
core behavior to satisfy a documentation sentence.
