#!/bin/sh
# Runs once, on the first start of an empty Postgres volume.
# Creates the runtime role the API connects with. The owner role (POSTGRES_USER) owns the schema
# and runs Flyway. The app role gets DML on tables the owner creates. Flyway migration V001 then
# revokes UPDATE/DELETE on audit_log from the app role (TRD section 3 Security, AUD-02).
set -eu

psql -v ON_ERROR_STOP=1 \
     -v app_user="$APP_DB_USER" -v app_password="$APP_DB_PASSWORD" -v db="$POSTGRES_DB" \
     --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'SQL'
CREATE ROLE :"app_user" LOGIN PASSWORD :'app_password';
GRANT CONNECT ON DATABASE :"db" TO :"app_user";
GRANT USAGE ON SCHEMA public TO :"app_user";
ALTER DEFAULT PRIVILEGES IN SCHEMA public
  GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO :"app_user";
ALTER DEFAULT PRIVILEGES IN SCHEMA public
  GRANT USAGE, SELECT ON SEQUENCES TO :"app_user";
ALTER DATABASE :"db" SET timezone TO 'UTC';
SQL
