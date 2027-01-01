CREATE TABLE IF NOT EXISTS hash_verification_reports
(
    id          bigserial PRIMARY KEY,
    report      jsonb,
    queued_by   varchar(255) NOT NULL,
    queued_at   timestamp NOT NULL DEFAULT current_timestamp,
    finished_at timestamp,
    status      varchar(50) NOT NULL
);
