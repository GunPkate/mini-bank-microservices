-- Runs only when the Postgres volume is created for the first time.
-- account_db is created by POSTGRES_DB in docker-compose.yml.
CREATE DATABASE transfer_db;
CREATE DATABASE notification_db;
