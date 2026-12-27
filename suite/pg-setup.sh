#!/usr/bin/env bash
# PostgreSQL for the user-action scenarios, no Docker: apt package, trust auth on localhost, host name dpdb, statement log
# in /dblog/pg.log (the Data Profiler suite proves from it which queries were sent). Needs root. Fixture: Data Profiler's tools/it/fixture.sql.
set -euo pipefail
REPOS=${REPOS:-$(cd "$(dirname "$0")/../.." && pwd)}
command -v pg_ctlcluster >/dev/null || { apt-get update -qq && apt-get install -y -qq postgresql; }
V=$(ls /usr/lib/postgresql | sort -n | tail -1)
mkdir -p /dblog && chown postgres /dblog
sed -i 's/^\(host .*\)scram-sha-256/\1trust/' /etc/postgresql/$V/main/pg_hba.conf
pg_ctlcluster "$V" main start 2>/dev/null || true; sleep 3
su postgres -c "psql -qc \"create user dp superuser\"" 2>/dev/null || true
su postgres -c "psql -qc 'create database dp owner dp'" 2>/dev/null || true
su postgres -c "psql -qc \"alter system set logging_collector=on\" -c \"alter system set log_directory='/dblog'\" -c \"alter system set log_filename='pg.log'\" -c \"alter system set log_statement='all'\" -c \"alter system set log_file_mode='0644'\""
pg_ctlcluster "$V" main restart; sleep 3
grep -q dpdb /etc/hosts || echo "127.0.0.1 dpdb" >> /etc/hosts
psql -U dp -h dpdb -d dp -q -v ON_ERROR_STOP=1 -f "$REPOS/dbeaver-data-profiler/tools/it/fixture.sql" 2>&1 | grep -v "already exists" || true
psql -U dp -h dpdb -d dp -Atc "select count(*) from dp_sales"
