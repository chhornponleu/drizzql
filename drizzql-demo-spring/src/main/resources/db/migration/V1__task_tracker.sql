CREATE TABLE projects (
    tenant_id TEXT NOT NULL,
    id BIGINT NOT NULL,
    name TEXT NOT NULL,
    PRIMARY KEY (tenant_id, id)
);

CREATE TABLE users (
    tenant_id TEXT NOT NULL,
    id BIGINT NOT NULL,
    name TEXT NOT NULL,
    PRIMARY KEY (tenant_id, id)
);

CREATE TABLE tasks (
    tenant_id TEXT NOT NULL,
    id BIGSERIAL NOT NULL,
    project_id BIGINT NOT NULL,
    assignee_id BIGINT,
    title TEXT NOT NULL,
    PRIMARY KEY (tenant_id, id),
    CONSTRAINT tasks_project_fk
        FOREIGN KEY (tenant_id, project_id) REFERENCES projects (tenant_id, id),
    CONSTRAINT tasks_assignee_fk
        FOREIGN KEY (tenant_id, assignee_id) REFERENCES users (tenant_id, id)
);

CREATE TABLE project_members (
    tenant_id TEXT NOT NULL,
    project_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (tenant_id, project_id, user_id),
    CONSTRAINT members_project_fk
        FOREIGN KEY (tenant_id, project_id) REFERENCES projects (tenant_id, id),
    CONSTRAINT members_user_fk
        FOREIGN KEY (tenant_id, user_id) REFERENCES users (tenant_id, id)
);

CREATE INDEX tasks_project_lookup ON tasks (tenant_id, project_id);
CREATE INDEX tasks_assignee_lookup ON tasks (tenant_id, assignee_id);
CREATE INDEX project_members_lookup ON project_members (tenant_id, project_id);
