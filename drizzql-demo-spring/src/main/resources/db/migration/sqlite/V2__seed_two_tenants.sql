INSERT INTO projects (tenant_id, id, name) VALUES
    ('alpha', 1, 'Alpha roadmap'),
    ('beta', 1, 'Beta roadmap');

INSERT INTO users (tenant_id, id, name) VALUES
    ('alpha', 1, 'Alice'),
    ('beta', 1, 'Bob');

INSERT INTO tasks (tenant_id, project_id, assignee_id, title) VALUES
    ('alpha', 1, 1, 'Ship core RC'),
    ('beta', 1, 1, 'Review beta scope');

INSERT INTO project_members (tenant_id, project_id, user_id) VALUES
    ('alpha', 1, 1),
    ('beta', 1, 1);
