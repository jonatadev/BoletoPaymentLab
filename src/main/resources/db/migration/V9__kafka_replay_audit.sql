CREATE TABLE kafka_replay_audit (
    request_id UUID PRIMARY KEY,
    operator_subject VARCHAR(255) NOT NULL,
    dlt_topic VARCHAR(249) NOT NULL,
    dlt_partition INTEGER NOT NULL CHECK (dlt_partition >= 0),
    dlt_offset BIGINT NOT NULL CHECK (dlt_offset >= 0),
    source_topic VARCHAR(249) NOT NULL,
    source_partition INTEGER NOT NULL CHECK (source_partition >= 0),
    source_offset BIGINT NOT NULL CHECK (source_offset >= 0),
    event_id UUID NOT NULL,
    requested_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_operator_subject VARCHAR(255),
    last_attempt_at TIMESTAMP WITH TIME ZONE,
    broker_confirmed_at TIMESTAMP WITH TIME ZONE,
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0)
);
