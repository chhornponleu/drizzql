CREATE TABLE todo_notes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    todo_id INTEGER NOT NULL REFERENCES todos(id) ON DELETE CASCADE,
    body TEXT NOT NULL
);

CREATE INDEX todo_notes_todo_id_idx ON todo_notes (todo_id, id);
