-- 1. Create the database 'safebank' if it doesn't already exist.
CREATE DATABASE IF NOT EXISTS safebank;

-- 2. Switch to using the newly created database.
USE safebank;

-- 3. Create the 'users' table.
-- 3. Create the 'users' table.
DROP TABLE IF EXISTS users;
CREATE TABLE IF NOT EXISTS users (
  id INT NOT NULL AUTO_INCREMENT PRIMARY KEY, 
  username VARCHAR(50) UNIQUE NOT NULL,
  password VARCHAR(100) NOT NULL,
  role VARCHAR(10) NOT NULL,
  name VARCHAR(100),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
-- 4. Create the 'accounts' table (with a foreign key to 'users').
CREATE TABLE IF NOT EXISTS accounts (
  id INT NOT NULL AUTO_INCREMENT,
  user_id INT NOT NULL,
  account_no VARCHAR(30) UNIQUE NOT NULL,
  balance DECIMAL(15,2) DEFAULT 0,
  acc_type VARCHAR(20),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 5. Create the 'transactions' log table (with foreign keys to 'accounts').
CREATE TABLE IF NOT EXISTS transactions (
  id INT AUTO_INCREMENT PRIMARY KEY,
  account_from INT,
  account_to INT,
  amount DECIMAL(15,2) NOT NULL,
  type VARCHAR(20) NOT NULL,
  description VARCHAR(255),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (account_from) REFERENCES accounts(id),
  FOREIGN KEY (account_to) REFERENCES accounts(id)
);

-- 6. Insert the default admin user.
-- Credentials: username: 'admin', password: 'admin123'
INSERT INTO users (username, password, role, name) 
VALUES ('admin','admin123','ADMIN','Administrator')
ON DUPLICATE KEY UPDATE username = username;

-- IMPORTANT: After running, confirm your MySQL server allows
-- login with username 'root' and password 'root', as the Java
-- code depends on these exact credentials.