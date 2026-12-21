CREATE TABLE IF NOT EXISTS operation_log (
  seq_no BIGINT PRIMARY KEY,
  op_id VARCHAR(64) NOT NULL UNIQUE,
  branch_id VARCHAR(32) NOT NULL,
  lamport BIGINT NOT NULL,
  type VARCHAR(16) NOT NULL,
  medicine_id VARCHAR(64) NOT NULL,
  batch_id VARCHAR(64) NOT NULL,
  batch_number VARCHAR(64) NOT NULL,
  expiry_date DATE NOT NULL,
  quantity BIGINT NOT NULL,
  unit_price_minor BIGINT NOT NULL,
  price_version BIGINT NOT NULL,
  occurred_at_ms BIGINT NOT NULL,
  counterpart_branch_id VARCHAR(32),
  rx_prescriber VARCHAR(64),
  rx_patient VARCHAR(128),
  rx_date DATE
);

CREATE TABLE IF NOT EXISTS central_update (
  version BIGINT PRIMARY KEY,
  type VARCHAR(16) NOT NULL,
  batch_id VARCHAR(64),
  medicine_id VARCHAR(64),
  price_minor BIGINT NOT NULL,
  at_ms BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS sync_state (
  id INT PRIMARY KEY,
  acknowledged_sequence BIGINT NOT NULL
);
