#!/usr/bin/env bash
# Starts a fresh database (Docker, port 55432) and the API jar (port 18080) for the end-to-end test.
# Needs: Docker, Java 21, the built jar (cd backend && ./mvnw -DskipTests package), and the dev Gotenberg + MailHog
# (docker compose -f infra/docker-compose.dev.yml up -d gotenberg mailhog).
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/../.." && pwd)
docker rm -f bhairavi-e2e-db >/dev/null 2>&1 || true
docker run -d --name bhairavi-e2e-db -p 127.0.0.1:55432:5432 \
  -e POSTGRES_DB=bhairavi -e POSTGRES_USER=bhairavi_owner -e POSTGRES_PASSWORD=e2e_owner_pw \
  -e APP_DB_USER=bhairavi_app -e APP_DB_PASSWORD=e2e_app_pw -e TZ=UTC \
  -v "$ROOT/infra/postgres/init:/docker-entrypoint-initdb.d:ro" postgres:16-alpine >/dev/null
for i in $(seq 1 60); do
  docker exec bhairavi-e2e-db pg_isready -U bhairavi_owner -d bhairavi >/dev/null 2>&1 && break; sleep 1
done
sleep 2
JAR=$(ls "$ROOT"/backend/target/bhairavi-api-*.jar | head -1)
RUN=$(mktemp -d)   # empty working folder: the dev infra/.env is never read
cd "$RUN"
set -a; . "$HERE/e2e.env"; set +a
exec java -jar "$JAR"
