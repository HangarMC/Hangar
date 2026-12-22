ALTER TABLE notifications
    ALTER COLUMN message_args TYPE varchar(1000)[],
    ALTER COLUMN action TYPE text;
