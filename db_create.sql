PostgreSQL setup for the builder application
============================================

Run these commands as a PostgreSQL administrator using psql, initially
connected to an administrative database such as postgres.
Replace both example passwords with strong, different passwords.
Do not commit real passwords to Git. These commands are intended for a new
database and new users; they cannot be rerun unchanged.
CREATE DATABASE cannot be executed inside a transaction.

-- 1. Users and database (run while connected to postgres).
CREATE ROLE builder_app LOGIN PASSWORD 'builder_pass'; --builder_pass
CREATE ROLE builder_migrator LOGIN PASSWORD 'builder_migrator_pass'; --builder_migrator_pass

CREATE DATABASE builder OWNER builder_migrator;

-- Restrict access to the new database and allow only the required users.
REVOKE CONNECT, TEMPORARY ON DATABASE builder FROM PUBLIC;
GRANT CONNECT ON DATABASE builder TO builder_app, builder_migrator;

-- 2. Connect to the new database (this is a psql command, not SQL).
\connect builder

-- Run the remaining commands while connected to the builder database.
CREATE SCHEMA core AUTHORIZATION builder_migrator;

-- 3. Set the following values in the project's .env file (not SQL commands):
-- DB_USERNAME=builder_app
-- DB_PASSWORD=<app password>
-- LIQUIBASE_DB_USERNAME=builder_migrator
-- LIQUIBASE_DB_PASSWORD=<Liquibase password>
-- DB_URL and DB_URL_CONTAINER must point to the builder database at the appropriate address.

-- 4. Start the application so Liquibase creates the tables in the core schema.
-- Then run this command as an administrator or builder_migrator:
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE core.builder_users TO builder_app;
-- Liquibase grants schema usage and access to core.builder_jobs automatically.

-- Grant only the required permissions on future tables or sequences separately,
-- for example in the relevant Liquibase changeset or as an administrator:
-- GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE core.table_name TO builder_app;
-- GRANT USAGE, SELECT ON SEQUENCE core.sequence_name TO builder_app;
-- Automatic permissions on every table are intentionally not granted: otherwise
-- the application could also write to Liquibase's databasechangelog and
-- databasechangeloglock tables.
