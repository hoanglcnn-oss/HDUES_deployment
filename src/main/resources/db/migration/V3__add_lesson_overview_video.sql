-- Add an optional overview YouTube link for each lesson.
ALTER TABLE lesson
    ADD COLUMN IF NOT EXISTS overview_video_url TEXT;
