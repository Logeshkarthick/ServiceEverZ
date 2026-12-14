-- ============================================================================
-- Migration: Freeze Window "Reason" — free text -> predefined dropdown
-- ----------------------------------------------------------------------------
-- This project does not use a schema-migration tool (no Flyway/Liquibase is
-- configured — see application.properties, spring.jpa.hibernate.ddl-auto=update).
-- Hibernate will automatically ADD the new columns below on next application
-- startup, but it will NOT rename or drop the old `reason` column. Run this
-- script manually against the `serviceeverz` database to complete the
-- migration cleanly (safe to run multiple times).
-- ============================================================================

-- 1. Add the new columns (harmless no-op if Hibernate already created them).
ALTER TABLE freeze_windows
    ADD COLUMN IF NOT EXISTS reason_code  VARCHAR(64)  NULL,
    ADD COLUMN IF NOT EXISTS reason_detail TEXT        NULL;

-- 2. Backfill reason_code for any existing rows created before this change,
--    matching the old free-text reason to the closest predefined value.
--    Anything that doesn't match a known label falls back to OTHER, with the
--    original free text preserved in reason_detail so no data is lost.
UPDATE freeze_windows
SET reason_code = CASE
        WHEN reason = 'Planned Maintenance'            THEN 'PLANNED_MAINTENANCE'
        WHEN reason = 'Major Release / Deployment'      THEN 'MAJOR_RELEASE_DEPLOYMENT'
        WHEN reason = 'Year-End Freeze'                 THEN 'YEAR_END_FREEZE'
        WHEN reason = 'Holiday Period'                  THEN 'HOLIDAY_PERIOD'
        WHEN reason = 'Peak Business Period'             THEN 'PEAK_BUSINESS_PERIOD'
        WHEN reason = 'Infrastructure Upgrade'           THEN 'INFRASTRUCTURE_UPGRADE'
        WHEN reason = 'Security Patching'                THEN 'SECURITY_PATCHING'
        WHEN reason = 'Network Maintenance'              THEN 'NETWORK_MAINTENANCE'
        WHEN reason = 'Compliance / Audit Period'        THEN 'COMPLIANCE_AUDIT_PERIOD'
        WHEN reason = 'Disaster Recovery Testing'        THEN 'DISASTER_RECOVERY_TESTING'
        ELSE 'OTHER'
    END
WHERE reason_code IS NULL;

UPDATE freeze_windows
SET reason_detail = reason
WHERE reason_code = 'OTHER' AND reason_detail IS NULL;

-- 3. Enforce NOT NULL now that every row has a reason_code.
ALTER TABLE freeze_windows
    MODIFY COLUMN reason_code VARCHAR(64) NOT NULL;

-- 4. Drop the old free-text column once you have verified the backfill above.
--    (Left commented out intentionally — uncomment after verification.)
-- ALTER TABLE freeze_windows DROP COLUMN reason;
