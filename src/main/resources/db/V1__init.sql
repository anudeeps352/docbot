CREATE TABLE IF NOT EXISTS documents (
  id             INTEGER PRIMARY KEY,
  drive_file_id  TEXT UNIQUE NOT NULL,
  file_name      TEXT NOT NULL,
  mime_type      TEXT,
  drive_modified TEXT,
  doc_type       TEXT,
  title          TEXT,
  summary        TEXT,
  full_text      TEXT,
  extractor      TEXT,
  confidence     TEXT,
  created_at     TEXT DEFAULT CURRENT_TIMESTAMP,
  updated_at     TEXT
);

CREATE TABLE IF NOT EXISTS doc_fields (
  doc_id  INTEGER REFERENCES documents(id) ON DELETE CASCADE,
  name    TEXT,
  value   TEXT,
  valid   INTEGER,
  PRIMARY KEY (doc_id, name)
);

CREATE TABLE IF NOT EXISTS agent_runs (
  id          INTEGER PRIMARY KEY,
  question    TEXT,
  steps_json  TEXT,
  answer      TEXT,
  model       TEXT,
  tokens_in   INTEGER,
  tokens_out  INTEGER,
  created_at  TEXT DEFAULT CURRENT_TIMESTAMP
);
