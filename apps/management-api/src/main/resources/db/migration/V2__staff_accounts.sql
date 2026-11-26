CREATE TABLE miraenow_private.staff_accounts (
    namespace varchar(64) NOT NULL,
    auth_user_id uuid NOT NULL,
    account_id varchar(80) NOT NULL,
    display_name varchar(80) NOT NULL,
    role varchar(10) NOT NULL CHECK (role IN ('OWNER','MANAGER','TEACHER')),
    academy_id varchar(1),
    teaching_assignment varchar(30) NOT NULL DEFAULT '',
    enabled boolean NOT NULL DEFAULT true,
    PRIMARY KEY (namespace, auth_user_id),
    UNIQUE (namespace, account_id),
    CHECK ((role = 'OWNER' AND academy_id IS NULL) OR (role <> 'OWNER' AND academy_id IS NOT NULL AND academy_id IN ('a','b')))
);
ALTER TABLE miraenow_private.staff_accounts ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON miraenow_private.staff_accounts FROM PUBLIC;
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        REVOKE ALL ON miraenow_private.staff_accounts FROM anon;
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        REVOKE ALL ON miraenow_private.staff_accounts FROM authenticated;
    END IF;
END $$;
