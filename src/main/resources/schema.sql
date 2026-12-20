CREATE TABLE IF NOT EXISTS samples (
  event_id UUID PRIMARY KEY,
  service VARCHAR(40) NOT NULL,
  route VARCHAR(96) NOT NULL,
  status_code INTEGER NOT NULL,
  elapsed INTEGER NOT NULL,
  detail VARCHAR(180) NOT NULL,
  received BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS sample_time ON samples(received);
CREATE INDEX IF NOT EXISTS service_time ON samples(service, received);
