CREATE TABLE IF NOT EXISTS errand_event (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  errand_id BIGINT, action VARCHAR(255), eta_minutes INT, at DATETIME(6)
);
CREATE TABLE IF NOT EXISTS runner_status (
  user_id BIGINT PRIMARY KEY,
  available BIT NOT NULL
);
