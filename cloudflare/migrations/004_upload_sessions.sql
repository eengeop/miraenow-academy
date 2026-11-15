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
