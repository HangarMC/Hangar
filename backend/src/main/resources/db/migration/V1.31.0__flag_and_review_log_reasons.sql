-- Historical logs have no direct reference to the corresponding flag or review message.
WITH flags AS (
    SELECT f.*,
           CASE f.reason
               WHEN 0 THEN 'project.flag.flags.inappropriateContent'
               WHEN 1 THEN 'project.flag.flags.impersonation'
               WHEN 2 THEN 'project.flag.flags.spam'
               WHEN 3 THEN 'project.flag.flags.malIntent'
               WHEN 4 THEN 'project.flag.flags.other'
           END || E'\n' || f.comment AS log_reason
    FROM project_flags f
),
events AS (
    SELECT id, project_id, user_id, created_at, 'project_flagged'::logged_action_type AS action, log_reason
    FROM flags
    UNION ALL
    SELECT id, project_id, resolved_by, resolved_at, 'project_flag_resolved'::logged_action_type, log_reason
    FROM flags
    WHERE resolved_at IS NOT NULL AND resolved_by IS NOT NULL
),
matches AS (
    SELECT a.id AS log_id, e.log_reason,
           count(*) OVER (PARTITION BY a.id) AS log_matches,
           count(*) OVER (PARTITION BY e.id, e.action) AS event_matches
    FROM events e
    JOIN logged_actions_project a ON a.project_id = e.project_id
        AND a.user_id = e.user_id
        AND a.action = e.action
        AND a.created_at >= e.created_at
        AND a.created_at <= e.created_at + interval '1 minute'
)
UPDATE logged_actions_project a
SET reason = matches.log_reason
FROM matches
WHERE a.id = matches.log_id AND matches.log_matches = 1 AND matches.event_matches = 1
    AND a.reason = '' AND matches.log_reason IS NOT NULL;

WITH matches AS (
    SELECT a.id AS log_id, m.args ->> 'msg' AS log_reason,
           count(*) OVER (PARTITION BY a.id) AS log_matches,
           count(*) OVER (PARTITION BY m.id) AS message_matches
    FROM logged_actions_version a
    JOIN project_version_reviews r ON r.version_id = a.version_id AND r.user_id = a.user_id
    JOIN project_version_review_messages m ON m.review_id = r.id
        AND m.action = 2
        AND m.created_at >= a.created_at
        AND m.created_at <= a.created_at + interval '1 minute'
        AND jsonb_typeof(m.args -> 'msg') = 'string'
    WHERE a.action = 'version_review_state_changed'
        AND a.old_state = 'Under Review' AND a.new_state = 'Unreviewed'
)
UPDATE logged_actions_version a
SET reason = matches.log_reason
FROM matches
WHERE a.id = matches.log_id AND matches.log_matches = 1 AND matches.message_matches = 1
    AND a.reason = '' AND matches.log_reason <> '';
