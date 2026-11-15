ALTER TABLE notices ADD COLUMN preview_key TEXT;
CREATE UNIQUE INDEX IF NOT EXISTS notices_preview_key ON notices(preview_key);
