CREATE TABLE IF NOT EXISTS support_message_reads (
    reader_id TEXT NOT NULL,
    message_id TEXT NOT NULL,
    read_at DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (reader_id, message_id)
);
