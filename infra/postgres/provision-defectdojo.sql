-- Creates the DefectDojo role and database on the shared PostgreSQL server.
-- Safe to run repeatedly. Run as a PostgreSQL administrator with
-- DD_DATABASE_PASSWORD in the environment.
\set ON_ERROR_STOP on
\getenv dd_password DD_DATABASE_PASSWORD

SELECT 'CREATE ROLE defectdojo LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE'
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'defectdojo')
\gexec

-- Keep the password out of the server log if this statement fails.
SET log_min_error_statement = panic;
ALTER ROLE defectdojo PASSWORD :'dd_password';

SELECT 'CREATE DATABASE defectdojo OWNER defectdojo'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'defectdojo')
\gexec

REVOKE ALL ON DATABASE defectdojo FROM PUBLIC;
