-- V3: Add chunk sequence tracking and transcript chunk index
ALTER TABLE call_sessions ADD COLUMN last_chunk_seq INT DEFAULT 0;

ALTER TABLE transcript_segments ADD COLUMN chunk_seq INT;
