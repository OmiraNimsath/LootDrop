-- ShedLock's lock table: one row per scheduled job. A worker runs a job only while it holds
-- the job's row (lock_until in the future), so the job runs on one worker at a time.
--
-- The times are timestamp WITHOUT time zone, unlike the rest of the schema, because that is
-- what ShedLock expects when it uses the database clock: it writes and compares UTC clock
-- times, timezone('utc', CURRENT_TIMESTAMP). In a timestamptz column PostgreSQL would read those
-- in the session's time zone (taken from the JVM), so workers in different zones would disagree.
CREATE TABLE shedlock (
    name       varchar(64)  NOT NULL PRIMARY KEY,
    lock_until timestamp    NOT NULL,
    locked_at  timestamp    NOT NULL,
    locked_by  varchar(255) NOT NULL
);
