#!/usr/bin/env bash
# Real StarRocks 3.3 without Docker, for the Ghost-on-StarRocks scenario (X-SGT-STARROCKS). Needs ~4 GB disk, java 21, mariadb-client.
# Then run: SR_PORT=9030 SR_JAR=<starrocks-connector-j jar> bash suite/run.sh live    (SR_JAR: Maven Central com.starrocks:starrocks-connector-j:1.1.2)
set -euo pipefail
D=${1:-/tmp/sr}; mkdir -p "$D"; cd "$D"
[ -d StarRocks-3.3.22-ubuntu-amd64 ] || { curl -fsSL --retry 5 https://releases.starrocks.io/starrocks/StarRocks-3.3.22-ubuntu-amd64.tar.gz | tar xz; }
cd StarRocks-3.3.22-ubuntu-amd64; mkdir -p fe/meta be/storage
echo "priority_networks = 127.0.0.1/32" >>fe/conf/fe.conf
printf 'priority_networks = 127.0.0.1/32\nmin_file_descriptor_number = 10000\n' >>be/conf/be.conf   # BE refuses a hard ulimit -n below this
export JAVA_HOME=${SR_JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}
fe/bin/start_fe.sh --daemon
until mysql -h127.0.0.1 -P9030 -uroot -e 'select 1' >/dev/null 2>&1; do sleep 3; done
be/bin/start_be.sh --daemon
mysql -h127.0.0.1 -P9030 -uroot -e "ALTER SYSTEM ADD BACKEND '127.0.0.1:9050'"; sleep 25
mysql -h127.0.0.1 -P9030 -uroot -e "create database if not exists dp; use dp;
 create table if not exists sr_orders(id int, customer varchar(64), amount decimal(10,2)) distributed by hash(id) buckets 1 properties('replication_num'='1');
 insert into sr_orders values (1,'Aida',10.5),(2,'Bek',20);
 create table if not exists sr_customers(id int, name varchar(64)) distributed by hash(id) buckets 1 properties('replication_num'='1');"
