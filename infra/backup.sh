#!/usr/bin/env bash
# Daily database backup (NFR-06, TRD section 8): pg_dump → encrypted with AES-256 → S3 (or a folder for tests).
# Uploaded files already live in the S3 files bucket with versioning on; this script backs up the database.
# Cron on the server (02:30 IST):  30 21 * * * /opt/bhairavi/app/infra/backup.sh >> /var/log/bhairavi-backup.log 2>&1
#
# Settings (from /opt/bhairavi/.env, or the environment):
#   BACKUP_TARGET          s3://<backup-bucket>/db  or  file:///some/folder (local test)
#   BACKUP_PASSPHRASE_FILE file with the encryption passphrase (keep a copy OFF the server, e.g. in the office safe)
#   PG_CONTAINER           Postgres container name (default bhairavi-postgres-1)
#   POSTGRES_DB, POSTGRES_OWNER_USER
#   BACKUP_KEEP_DAYS       days to keep in a file:// target (S3 uses a lifecycle rule, see deploy guide); default 30
set -euo pipefail

ENV_FILE=${ENV_FILE:-/opt/bhairavi/.env}
if [[ -f "$ENV_FILE" ]]; then set -a; . "$ENV_FILE"; set +a; fi

: "${BACKUP_TARGET:?set BACKUP_TARGET}"
: "${BACKUP_PASSPHRASE_FILE:?set BACKUP_PASSPHRASE_FILE}"
PG_CONTAINER=${PG_CONTAINER:-bhairavi-postgres-1}
DB=${POSTGRES_DB:-bhairavi}
DB_USER=${POSTGRES_OWNER_USER:-bhairavi_owner}
KEEP=${BACKUP_KEEP_DAYS:-30}
STAMP=$(date -u +%Y%m%dT%H%M%SZ)
NAME="bhairavi-db-${STAMP}.dump.enc"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

echo "[$(date -u +%FT%TZ)] backup start → ${BACKUP_TARGET}/${NAME}"
docker exec "$PG_CONTAINER" pg_dump -U "$DB_USER" -d "$DB" -Fc --no-owner \
  | openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt -pass "file:${BACKUP_PASSPHRASE_FILE}" -out "$WORK/$NAME"
openssl dgst -sha256 "$WORK/$NAME" | awk '{print $NF}' > "$WORK/$NAME.sha256"
SIZE=$(stat -c %s "$WORK/$NAME")
if (( SIZE < 1024 )); then echo "backup too small ($SIZE bytes) – something is wrong" >&2; exit 1; fi

case "$BACKUP_TARGET" in
  s3://*)
    docker run --rm -v "$WORK:/b:ro" -e AWS_ACCESS_KEY_ID -e AWS_SECRET_ACCESS_KEY -e AWS_DEFAULT_REGION="${AWS_REGION:-ap-south-1}" \
      amazon/aws-cli:2.22.35 s3 cp --only-show-errors "/b/$NAME" "${BACKUP_TARGET}/${NAME}"
    docker run --rm -v "$WORK:/b:ro" -e AWS_ACCESS_KEY_ID -e AWS_SECRET_ACCESS_KEY -e AWS_DEFAULT_REGION="${AWS_REGION:-ap-south-1}" \
      amazon/aws-cli:2.22.35 s3 cp --only-show-errors "/b/$NAME.sha256" "${BACKUP_TARGET}/${NAME}.sha256"
    ;;
  file://*)
    DIR=${BACKUP_TARGET#file://}
    mkdir -p "$DIR"
    cp "$WORK/$NAME" "$WORK/$NAME.sha256" "$DIR/"
    find "$DIR" -name 'bhairavi-db-*.dump.enc*' -mtime "+$KEEP" -delete
    ;;
  *) echo "BACKUP_TARGET must start with s3:// or file://" >&2; exit 1 ;;
esac
echo "[$(date -u +%FT%TZ)] backup done: ${NAME} (${SIZE} bytes)"
