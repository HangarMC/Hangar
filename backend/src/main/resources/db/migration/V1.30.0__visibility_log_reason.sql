ALTER TABLE logged_actions_project ADD COLUMN IF NOT EXISTS reason text NOT NULL DEFAULT '';
ALTER TABLE logged_actions_version ADD COLUMN IF NOT EXISTS reason text NOT NULL DEFAULT '';

-- Only backfill one-to-one matches: older logs do not reference their visibility change.
WITH matches AS (
    SELECT a.id AS log_id, v.comment,
           count(*) OVER (PARTITION BY a.id) AS log_matches,
           count(*) OVER (PARTITION BY v.id) AS visibility_matches
    FROM logged_actions_project a
    JOIN project_visibility_changes v ON v.project_id = a.project_id
        AND v.created_by = a.user_id
        AND a.created_at >= v.created_at
        AND a.created_at <= v.created_at + interval '1 minute'
        AND a.new_state = CASE v.visibility
            WHEN 0 THEN 'visibility.name.public'
            WHEN 1 THEN 'visibility.name.new'
            WHEN 2 THEN 'visibility.name.needsChanges'
            WHEN 3 THEN 'visibility.name.needsApproval'
            WHEN 4 THEN 'visibility.name.softDelete'
        END
    WHERE a.action = 'project_visibility_changed'
)
UPDATE logged_actions_project a
SET reason = matches.comment
FROM matches
WHERE a.id = matches.log_id AND matches.log_matches = 1 AND matches.visibility_matches = 1
    AND a.reason = '' AND matches.comment <> '';

WITH matches AS (
    SELECT a.id AS log_id, v.comment,
           count(*) OVER (PARTITION BY a.id) AS log_matches,
           count(*) OVER (PARTITION BY v.id) AS visibility_matches
    FROM logged_actions_version a
    JOIN project_version_visibility_changes v ON v.version_id = a.version_id
        AND v.created_by = a.user_id
        AND a.created_at >= v.created_at
        AND a.created_at <= v.created_at + interval '1 minute'
        AND a.new_state = CASE v.visibility
            WHEN 0 THEN 'visibility.name.public'
            WHEN 1 THEN 'visibility.name.new'
            WHEN 2 THEN 'visibility.name.needsChanges'
            WHEN 3 THEN 'visibility.name.needsApproval'
            WHEN 4 THEN 'visibility.name.softDelete'
        END
    WHERE a.action = 'version_visibility_changed'
)
UPDATE logged_actions_version a
SET reason = matches.comment
FROM matches
WHERE a.id = matches.log_id AND matches.log_matches = 1 AND matches.visibility_matches = 1
    AND a.reason = '' AND matches.comment <> '';
