#!/bin/bash
set -euo pipefail

DB_NAME="${CDB_DB_NAME:-cdb}"
DB_USER="${CDB_DB_USER:-cdb}"
DB_PASSWORD="${CDB_DB_PASSWORD:-cdb}"
DB_PROFILE="${CDB_DB_PROFILE:-clean}"
CDB_LOCAL_ADMIN_USERNAME="${CDB_LOCAL_ADMIN_USERNAME:-cdb}"
CDB_LOCAL_ADMIN_PASSWORD_HASH="${CDB_LOCAL_ADMIN_PASSWORD_HASH:-}"
SQL_ROOT=/opt/componentdb/db/sql

if [[ ! "$DB_NAME" =~ ^[a-zA-Z0-9_]+$ || ! "$DB_USER" =~ ^[a-zA-Z0-9_]+$ ]]; then
  echo "CDB_DB_NAME and CDB_DB_USER must contain only letters, numbers, and underscores" >&2
  exit 1
fi

if [[ "$DB_PROFILE" != "clean" && "$DB_PROFILE" != "test" ]]; then
  echo "CDB_DB_PROFILE must be clean or test" >&2
  exit 1
fi

if [[ ! "$CDB_LOCAL_ADMIN_USERNAME" =~ ^[a-zA-Z0-9_]+$ ]]; then
  echo "CDB_LOCAL_ADMIN_USERNAME must contain only letters, numbers, and underscores" >&2
  exit 1
fi

mysql_bin=(mysql --protocol=socket -uroot)
if [[ -n "${MARIADB_ROOT_PASSWORD:-}" ]]; then
  mysql_bin+=(--password="$MARIADB_ROOT_PASSWORD")
fi

"${mysql_bin[@]}" <<SQL
DROP DATABASE IF EXISTS \`$DB_NAME\`;
CREATE DATABASE \`$DB_NAME\` CHARACTER SET utf8;
CREATE USER IF NOT EXISTS '$DB_USER'@'%';
ALTER USER '$DB_USER'@'%' IDENTIFIED BY '$DB_PASSWORD';
GRANT ALL PRIVILEGES ON \`$DB_NAME\`.* TO '$DB_USER'@'%';
FLUSH PRIVILEGES;
SQL

"${mysql_bin[@]}" "$DB_NAME" < "$SQL_ROOT/create_cdb_tables.sql"
"${mysql_bin[@]}" "$DB_NAME" < "$SQL_ROOT/create_views.sql"
"${mysql_bin[@]}" "$DB_NAME" < "$SQL_ROOT/create_stored_procedures.sql"

# Load fixtures in dependency order, matching sbin/cdb_create_db.sh.
# Alphabetical globs load children before parents (e.g. allowed_entity_type_domain
# before domain) and fail on foreign keys.
populate_tables() {
  local dir="$1"
  shift
  local table sql_file
  for table in "$@"; do
    sql_file="$dir/populate_${table}.sql"
    if [[ -f "$sql_file" ]]; then
      echo "Populating ${table} from ${sql_file}"
      "${mysql_bin[@]}" "$DB_NAME" < "$sql_file"
    else
      echo "${sql_file} not found, skipping ${table}"
    fi
  done
}

populate_tables "$SQL_ROOT/static" \
  setting_type \
  domain \
  entity_type \
  allowed_entity_type_domain \
  relationship_type_handler \
  relationship_type

populate_tables "$SQL_ROOT/$DB_PROFILE" \
  user_info \
  user_group \
  user_user_group \
  user_group_setting \
  user_setting \
  entity_info \
  role_type \
  user_role \
  list \
  user_list \
  user_group_list \
  attachment \
  log_topic \
  log \
  log_attachment \
  log_level \
  system_log \
  item \
  item_element \
  item_element_history \
  item_element_log \
  item_element_list \
  item_category \
  item_item_category \
  item_type \
  item_item_type \
  item_category_item_type \
  item_project \
  item_item_project \
  item_entity_type \
  allowed_child_entity_type \
  source \
  item_source \
  resource_type_category \
  resource_type \
  connector_type \
  connector \
  item_connector \
  item_resource \
  item_element_relationship \
  item_element_relationship_history \
  property_type_handler \
  property_type_category \
  property_type \
  property_type_metadata \
  allowed_property_metadata_value \
  allowed_property_value \
  allowed_entity_type \
  allowed_property_domain \
  property_value \
  property_metadata \
  property_value_history \
  property_metadata_history \
  item_connector_property \
  item_element_relationship_property \
  item_element_property \
  connector_property

# Optional local portal password seeding for the default admin account.
# This keeps the default fixture/user flow, but allows a local password to be
# configured for containerized environments where interactive prompts are not possible.
if [[ -n "$CDB_LOCAL_ADMIN_PASSWORD_HASH" ]]; then
  if [[ "$CDB_LOCAL_ADMIN_PASSWORD_HASH" == *"'"* || "$CDB_LOCAL_ADMIN_PASSWORD_HASH" == *"\\"* ]]; then
    echo "CDB_LOCAL_ADMIN_PASSWORD_HASH contains unsupported characters." >&2
    exit 1
  fi

  if [[ "$CDB_LOCAL_ADMIN_PASSWORD_HASH" != *'$'* ]]; then
    echo "CDB_LOCAL_ADMIN_PASSWORD_HASH is missing the PBKDF2 delimiter '$'. In Compose .env files, escape it as '$$' (example: salt$$base64)." >&2
    exit 1
  fi

  admin_count=$("${mysql_bin[@]}" "$DB_NAME" -Nse "SELECT COUNT(*) FROM user_info WHERE username='${CDB_LOCAL_ADMIN_USERNAME}'")
  if [[ "$admin_count" -eq 0 ]]; then
    echo "Cannot seed local admin password: user '${CDB_LOCAL_ADMIN_USERNAME}' was not found in user_info." >&2
    exit 1
  fi

  "${mysql_bin[@]}" "$DB_NAME" <<SQL
UPDATE user_info
SET password='${CDB_LOCAL_ADMIN_PASSWORD_HASH}'
WHERE username='${CDB_LOCAL_ADMIN_USERNAME}';
SQL
  echo "Seeded local portal password hash for user '${CDB_LOCAL_ADMIN_USERNAME}'."
fi

"${mysql_bin[@]}" "$DB_NAME" < "$SQL_ROOT/create_triggers.sql"

echo "ComponentDB database '$DB_NAME' initialized with '$DB_PROFILE' fixtures"
