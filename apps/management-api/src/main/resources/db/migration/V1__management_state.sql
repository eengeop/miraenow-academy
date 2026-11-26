CREATE TABLE app_documents (
    namespace varchar(64) NOT NULL,
    document_key varchar(40) NOT NULL,
    revision bigint NOT NULL CHECK (revision > 0),
    payload jsonb NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (namespace, document_key)
);

-- The schema is intentionally not part of Supabase's public Data API.
REVOKE ALL ON SCHEMA miraenow_private FROM PUBLIC;
REVOKE ALL ON app_documents FROM PUBLIC;
ALTER TABLE app_documents ENABLE ROW LEVEL SECURITY;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        REVOKE ALL ON SCHEMA miraenow_private FROM anon;
        REVOKE ALL ON app_documents FROM anon;
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        REVOKE ALL ON SCHEMA miraenow_private FROM authenticated;
        REVOKE ALL ON app_documents FROM authenticated;
    END IF;
END $$;
