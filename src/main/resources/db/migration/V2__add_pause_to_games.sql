-- Pausing: the instant the current pause started (NULL while running) and the total time
-- spent paused in earlier pauses. Existing games keep running with no paused time.
ALTER TABLE games ADD COLUMN paused_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE games ADD COLUMN paused_millis BIGINT DEFAULT 0 NOT NULL;
