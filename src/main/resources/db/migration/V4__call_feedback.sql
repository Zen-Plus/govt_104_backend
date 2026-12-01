ALTER TABLE call_record
    ADD COLUMN direction VARCHAR(10),
    ADD COLUMN feedback_outcome VARCHAR(20),
    ADD COLUMN feedback_notes VARCHAR(2000),
    ADD COLUMN feedback_at TIMESTAMP;
