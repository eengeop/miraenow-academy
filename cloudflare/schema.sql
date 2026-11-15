CREATE TABLE IF NOT EXISTS notices (
  id TEXT PRIMARY KEY,
  object_key TEXT NOT NULL UNIQUE,
  preview_key TEXT UNIQUE,
  mime_type TEXT NOT NULL CHECK (mime_type IN ('image/png', 'image/jpeg', 'application/pdf')),
  student_name TEXT,
  admin_nonce TEXT,
  registered_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL CHECK (expires_at > registered_at AND expires_at <= registered_at + 2592000000)
);

CREATE TABLE IF NOT EXISTS links (
  digest TEXT PRIMARY KEY,
  notice_id TEXT NOT NULL REFERENCES notices(id),
  active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),
  issued_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL CHECK (expires_at > issued_at)
);

CREATE INDEX IF NOT EXISTS links_notice_active ON links(notice_id, active);

CREATE TABLE IF NOT EXISTS upload_sessions (
  id TEXT PRIMARY KEY,
  object_key TEXT NOT NULL UNIQUE,
  preview_key TEXT UNIQUE,
  mime_type TEXT NOT NULL CHECK (mime_type IN ('image/png', 'image/jpeg', 'application/pdf')),
  student_name TEXT NOT NULL,
  original_size INTEGER NOT NULL CHECK (original_size > 0 AND original_size <= 10485760),
  preview_size INTEGER CHECK (preview_size > 0 AND preview_size <= 3145728),
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL CHECK (expires_at > created_at AND expires_at <= created_at + 300000)
);
CREATE INDEX IF NOT EXISTS upload_sessions_expiry ON upload_sessions(expires_at);
