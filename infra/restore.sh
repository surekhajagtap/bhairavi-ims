#!/usr/bin/env bash
# Restore a database backup made by backup.sh (NFR-06).
#   infra/restore.sh <backup file or s3://… URL> <target database>
# The target database must NOT be the live one unless the app is stopped (see deploy guide → Restore).
# With CHECK=1 it restores into the given (new) database, compares row counts with the live database, prints the
# result and drops the copy – the monthly restore test.
set -euo pipefail

ENV_FILE=${ENV_FILE:-/opt/bhairavi/.env}
if [[ -f "$ENV_FILE" ]]; then set -a; . "$ENV_FILE"; set +a; fi
SRC=${1:?backup file or s3 URL}
TARGET_DB=${2:?target database name, e.g. bhairavi_restore_check}
: "${BACKUP_PASSPHRASE_FILE:?set BACKUP_PASSPHRASE_FILE}"
PG_CONTAINER=${PG_CONTAINER:-bhairavi-postgres-1}
LIVE_DB=${POSTGRES_DB:-bhairavi}
DB_USER=${POSTGRES_OWNER_USER:-bhairavi_owner}
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

case "$SRC" in
  s3://*)
    docker run --rm -v "$WORK:/b" -e AWS_ACCESS_KEY_ID -e AWS_SECRET_ACCESS_KEY -e AWS_DEFAULT_REGION="${AWS_REGION:-ap-south-1}" \
      amazon/aws-cli:2.22.35 s3 cp --only-show-errors "$SRC" /b/backup.enc
    ;;
  *) cp "$SRC" "$WORK/backup.enc" ;;
esac
if [[ -f "${SRC}.sha256" ]]; then
  [[ "$(openssl dgst -sha256 "$WORK/backup.enc" | awk '{print $NF}')" == "$(cat "${SRC}.sha256")" ]] \
    || { echo "checksum does not match – file damaged" >&2; exit 1; }
fi
openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass "file:${BACKUP_PASSPHRASE_FILE}" -in "$WORK/backup.enc" -out "$WORK/backup.dump"

psql() { docker exec -i "$PG_CONTAINER" psql -U "$DB_USER" -v ON_ERROR_STOP=1 -At "$@"; }
psql -d postgres -c "CREATE DATABASE \"$TARGET_DB\""
docker exec -i "$PG_CONTAINER" pg_restore -U "$DB_USER" -d "$TARGET_DB" --no-owner --exit-on-error < "$WORK/backup.dump"
echo "restored into $TARGET_DB"

if [[ "${CHECK:-0}" == "1" ]]; then
  TABLES="app_user investor investment payout cheque_leaf task attendance audit_log stored_file notification"
  FAIL=0
  for t in $TABLES; do
    live=$(psql -d "$LIVE_DB" -c "SELECT count(*) FROM $t")
    copy=$(psql -d "$TARGET_DB" -c "SELECT count(*) FROM $t")
    status=OK; (( copy > live )) && status=CHANGED   # live may have grown since the backup; more in copy is wrong
    (( copy > live )) && FAIL=1
    printf '%-14s live %8s  backup %8s  %s\n' "$t" "$live" "$copy" "$status"
  done
  psql -d postgres -c "DROP DATABASE \"$TARGET_DB\""
  (( FAIL == 0 )) && echo "RESTORE TEST PASSED" || { echo "RESTORE TEST FAILED" >&2; exit 1; }
fi
