CREATE TABLE IF NOT EXISTS wish (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT, item_id BIGINT,
  UNIQUE (user_id, item_id),
  FOREIGN KEY (user_id) REFERENCES users (id),
  FOREIGN KEY (item_id) REFERENCES item (id)
);
CREATE TABLE IF NOT EXISTS item_photo (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  item_id BIGINT, image VARCHAR(255),
  FOREIGN KEY (item_id) REFERENCES item (id)
);
