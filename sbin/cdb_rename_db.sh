#!/bin/bash

# Copyright (c) UChicago Argonne, LLC. All rights reserved.
# See LICENSE file.

#
# Script used for renaming a CDB database (MariaDB has no RENAME DATABASE).
# Tables are moved with RENAME TABLE (fast, no data copy); views, triggers,
# and routines are dumped from the source and recreated in the target.
# The target database must not exist or must be empty, unless --replace is
# given, in which case it is dropped first. The source is dropped afterwards.
# Connection settings are read from etc/$SOURCE_DB_NAME.deploy.conf if present.
#
# Usage:
#
# $0 SOURCE_DB_NAME TARGET_DB_NAME [--replace]
#
# The DB root password is read from stdin (or CDB_DB_ADMIN_PASSWORD).
#

if [ -z "$1" ] || [ -z "$2" ]; then
    echo "Usage: $0 SOURCE_DB_NAME TARGET_DB_NAME [--replace]"
    exit 1
fi
SOURCE_DB_NAME=$1
TARGET_DB_NAME=$2
REPLACE_TARGET=0
[ "$3" == "--replace" ] && REPLACE_TARGET=1

CDB_DB_HOST=127.0.0.1
CDB_DB_PORT=3306
CDB_DB_ADMIN_USER=root

CURRENT_DIR=`pwd`
MY_DIR=`dirname $0` && cd $MY_DIR && MY_DIR=`pwd`
cd $CURRENT_DIR

if [ -z "${CDB_ROOT_DIR}" ]; then
    CDB_ROOT_DIR=$MY_DIR/..
fi
CDB_ENV_FILE=${CDB_ROOT_DIR}/setup.sh
if [ ! -f ${CDB_ENV_FILE} ]; then
    echo "Environment file ${CDB_ENV_FILE} does not exist."
    exit 1
fi
. ${CDB_ENV_FILE} > /dev/null

deployConfigFile=$CDB_INSTALL_DIR/etc/${SOURCE_DB_NAME}.deploy.conf
if [ -f $deployConfigFile ]; then
    echo "Using deployment config file: $deployConfigFile"
    . $deployConfigFile
fi

if [ -z "$CDB_DB_ADMIN_PASSWORD" ]; then
    if [ -t 0 ]; then
        read -s -p "Enter DB root password: " CDB_DB_ADMIN_PASSWORD
        echo
    else
        read -r CDB_DB_ADMIN_PASSWORD
    fi
fi
# Pass the password via env so it does not show up in the process list.
export MYSQL_PWD=$CDB_DB_ADMIN_PASSWORD

connArgs="--port=$CDB_DB_PORT --host=$CDB_DB_HOST -u $CDB_DB_ADMIN_USER"
mysqlCmd="mariadb $connArgs"
dumpCmd="mariadb-dump $connArgs"

query() {
    $mysqlCmd -N -B -e "$1"
}

echo "Renaming database $SOURCE_DB_NAME -> $TARGET_DB_NAME"

if [ -z "`query "SHOW DATABASES LIKE '$SOURCE_DB_NAME'"`" ]; then
    echo "Source database $SOURCE_DB_NAME does not exist."
    exit 1
fi
if [ "$SOURCE_DB_NAME" == "$TARGET_DB_NAME" ]; then
    echo "Source and target database names must differ."
    exit 1
fi
if [ $REPLACE_TARGET == 1 ]; then
    echo "Dropping existing target database $TARGET_DB_NAME"
    query "DROP DATABASE IF EXISTS \`$TARGET_DB_NAME\`" || exit 1
fi
if [ -n "`query "SHOW DATABASES LIKE '$TARGET_DB_NAME'"`" ]; then
    targetCount=`query "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='$TARGET_DB_NAME'"`
    if [ "$targetCount" != "0" ]; then
        echo "Target database $TARGET_DB_NAME already exists and is not empty."
        exit 1
    fi
fi

tables=`query "SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA='$SOURCE_DB_NAME' AND TABLE_TYPE='BASE TABLE'"`
views=`query "SELECT TABLE_NAME FROM information_schema.VIEWS WHERE TABLE_SCHEMA='$SOURCE_DB_NAME'"`
triggers=`query "SELECT TRIGGER_NAME FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA='$SOURCE_DB_NAME'"`
charset=`query "SELECT DEFAULT_CHARACTER_SET_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='$SOURCE_DB_NAME'"`
collation=`query "SELECT DEFAULT_COLLATION_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='$SOURCE_DB_NAME'"`

tmpDir=`mktemp -d`
# Keep the dumped views/triggers/routines on failure so they can be recreated manually.
fail() {
    echo "ERROR: $1 (view/trigger/routine dumps kept in $tmpDir)"
    exit 1
}

# Capture non-table objects; they cannot be moved across databases with RENAME TABLE.
if [ -n "$views" ]; then
    $dumpCmd --no-data --skip-triggers $SOURCE_DB_NAME $views > $tmpDir/views.sql || fail "rename failed"
fi
$dumpCmd --no-data --no-create-info --routines --triggers $SOURCE_DB_NAME > $tmpDir/routines.sql || fail "rename failed"

dropSql=""
for v in $views; do dropSql="$dropSql DROP VIEW \`$SOURCE_DB_NAME\`.\`$v\`;"; done
for t in $triggers; do dropSql="$dropSql DROP TRIGGER \`$SOURCE_DB_NAME\`.\`$t\`;"; done

renameSql=""
for t in $tables; do
    [ -n "$renameSql" ] && renameSql="$renameSql,"
    renameSql="$renameSql \`$SOURCE_DB_NAME\`.\`$t\` TO \`$TARGET_DB_NAME\`.\`$t\`"
done

query "CREATE DATABASE IF NOT EXISTS \`$TARGET_DB_NAME\` CHARACTER SET $charset COLLATE $collation" || fail "rename failed"
if [ -n "$dropSql" ]; then
    query "$dropSql" || fail "rename failed"
fi
if [ -n "$renameSql" ]; then
    query "SET FOREIGN_KEY_CHECKS=0; RENAME TABLE $renameSql;" || fail "rename failed"
fi
if [ -f $tmpDir/views.sql ]; then
    $mysqlCmd -D $TARGET_DB_NAME < $tmpDir/views.sql || fail "rename failed"
fi
$mysqlCmd -D $TARGET_DB_NAME < $tmpDir/routines.sql || fail "rename failed"

remaining=`query "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='$SOURCE_DB_NAME'"`
if [ "$remaining" != "0" ]; then
    fail "source database $SOURCE_DB_NAME still has $remaining tables; not dropping it"
fi
query "DROP DATABASE \`$SOURCE_DB_NAME\`" || fail "could not drop $SOURCE_DB_NAME"
rm -rf $tmpDir

echo "Database $SOURCE_DB_NAME renamed to $TARGET_DB_NAME"
