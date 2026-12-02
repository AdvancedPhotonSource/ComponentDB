#!/bin/bash
set -euo pipefail

PAYARA=/opt/payara
ASADMIN="$PAYARA/bin/asadmin"
DOMAIN=${PAYARA_DOMAIN:-production}
DOMAIN_DIR="$PAYARA/glassfish/domains/$DOMAIN"

wait_for_mariadb() {
  local retries=60
  until (echo >/dev/tcp/${CDB_DB_HOST}/${CDB_DB_PORT}) >/dev/null 2>&1; do
    retries=$((retries - 1))
    if [[ $retries -eq 0 ]]; then
      echo "MariaDB did not become reachable at ${CDB_DB_HOST}:${CDB_DB_PORT}" >&2
      exit 1
    fi
    sleep 2
  done
}

wait_for_mariadb

if [[ ! -d "$DOMAIN_DIR" ]]; then
  "$ASADMIN" create-domain --checkports=false --nopassword=true "$DOMAIN"
fi

mkdir -p "$DOMAIN_DIR/lib/ext"
cp /opt/mariadb-java-client.jar "$DOMAIN_DIR/lib/ext/mariadb-java-client.jar"

"$ASADMIN" start-domain --verbose "$DOMAIN" &
ASADMIN_PID=$!

for _ in $(seq 1 120); do
  if "$ASADMIN" list-applications >/dev/null 2>&1; then
    break
  fi
  sleep 2
done

if ! "$ASADMIN" list-applications >/dev/null 2>&1; then
  echo "Payara domain '$DOMAIN' did not become ready for configuration" >&2
  exit 1
fi

# Recreate the CDB resources on every startup. This is intentional: it makes
# restarts idempotent and ensures that container environment changes are applied.
"$ASADMIN" delete-jdbc-resource CdbDataSource >/dev/null 2>&1 || true
"$ASADMIN" delete-jdbc-connection-pool --cascade=true CdbPool >/dev/null 2>&1 || true

"$ASADMIN" create-jdbc-connection-pool \
  --datasourceclassname org.mariadb.jdbc.MariaDbDataSource \
  --restype javax.sql.DataSource \
  --property "url=jdbc\:mariadb\://${CDB_DB_HOST}\:${CDB_DB_PORT}/${CDB_DB_NAME}:user=${CDB_DB_USER}:password=${CDB_DB_PASSWORD}" \
  CdbPool
"$ASADMIN" create-jdbc-resource --connectionpoolid CdbPool CdbDataSource

if [[ -f /opt/cdb/CdbWebPortal.war ]]; then
  "$ASADMIN" deploy --force=true --contextroot "$CDB_CONTEXT_ROOT" --name "$CDB_CONTEXT_ROOT" /opt/cdb/CdbWebPortal.war
else
  echo "Missing /opt/cdb/CdbWebPortal.war" >&2
  exit 1
fi

wait_for_pid() {
  wait "$ASADMIN_PID"
}
trap '"$ASADMIN" stop-domain "$DOMAIN" >/dev/null 2>&1 || true' TERM INT
wait_for_pid
