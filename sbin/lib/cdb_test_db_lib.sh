#!/bin/bash

# Copyright (c) UChicago Argonne, LLC. All rights reserved.
# See LICENSE file.

#
# Shared helpers for swapping the test database in and reverting to the original.
# Sourced by cdb_test.sh, cdb_test_db.sh and cdb_revert_test_db.sh.
# The preserve state is saved to a file so the revert can happen in a later session.
#

# Resolve sbin/ (parent of sbin/lib/) where the invoked scripts live.
CDB_SBIN_DIR=`cd \`dirname ${BASH_SOURCE[0]}\`/.. && pwd`
CDB_TEST_DB_DIST_DIR=`cd $CDB_SBIN_DIR/.. && pwd`
if [ -z "$CDB_INSTALL_DIR" ]; then
    . $CDB_TEST_DB_DIST_DIR/setup.sh > /dev/null
fi
CDB_TEST_DB_NAME=cdb
CDB_TEST_DB_STATE_FILE=$CDB_INSTALL_DIR/var/${CDB_TEST_DB_NAME}.test_db.state

cdb_read_db_password() {
    if [ -z "$db_password" ]; then
        echo -n "Database root password: "
        read -s db_password
        echo
    fi
}

cdb_revert_hint() {
    echo "Revert to the original database with: make revert-test-db"
}

# Prompt for how to preserve the current database and do it.
cdb_preserve_db() {
    if [ -f $CDB_TEST_DB_STATE_FILE ]; then
        echo "A previous test database session has not been reverted:"
        cat $CDB_TEST_DB_STATE_FILE
        cdb_revert_hint
        return 1
    fi

    printf "\nPreserve the current $CDB_TEST_DB_NAME database while the test database is installed?\n"
    printf "  [R]ename it aside and rename it back afterwards (default; fast, no data copy)\n"
    printf "  [B]ack up and restore from the dump\n"
    printf "  [N]o, overwrite it\n"
    printf "Choice [R/b/n]: "
    read -r preserve_response

    local timestamp=`date +%Y%m%d%H%M%S`
    local mode ref
    case "$preserve_response" in
        [Nn]*) return 0 ;;
        [Bb]*)
            mode=backup
            ref=$CDB_INSTALL_DIR/backup/$CDB_TEST_DB_NAME/pretest_$timestamp
            $CDB_SBIN_DIR/cdb_backup_db.sh $CDB_TEST_DB_NAME $ref || return 1
            ;;
        *)
            mode=rename
            ref=${CDB_TEST_DB_NAME}_pretest_$timestamp
            echo $db_password | $CDB_SBIN_DIR/cdb_rename_db.sh $CDB_TEST_DB_NAME $ref || return 1
            ;;
    esac

    mkdir -p `dirname $CDB_TEST_DB_STATE_FILE`
    printf "preserve_mode=$mode\npreserve_ref=$ref\n" > $CDB_TEST_DB_STATE_FILE
}

cdb_deploy_test_db() {
    if ! yes $db_password | $CDB_SBIN_DIR/cdb_create_db.sh $CDB_TEST_DB_NAME $CDB_TEST_DB_DIST_DIR/db/sql/test; then
        echo "Test database creation failed."
        [ -f $CDB_TEST_DB_STATE_FILE ] && cdb_revert_hint
        return 1
    fi
}

# Restore the original database recorded in the state file.
cdb_revert_db() {
    if [ ! -f $CDB_TEST_DB_STATE_FILE ]; then
        echo "No preserved database recorded; the test database remains installed as $CDB_TEST_DB_NAME."
        return 0
    fi
    local preserve_mode preserve_ref
    . $CDB_TEST_DB_STATE_FILE

    case "$preserve_mode" in
        rename)
            echo $db_password | $CDB_SBIN_DIR/cdb_rename_db.sh $preserve_ref $CDB_TEST_DB_NAME --replace || return 1
            ;;
        backup)
            yes $db_password | $CDB_SBIN_DIR/cdb_create_db.sh $CDB_TEST_DB_NAME $preserve_ref || return 1
            ;;
        *)
            echo "Unknown preserve mode '$preserve_mode' in $CDB_TEST_DB_STATE_FILE"
            return 1
            ;;
    esac
    rm -f $CDB_TEST_DB_STATE_FILE
    echo "Original $CDB_TEST_DB_NAME database restored; restart Payara to reconnect."
}

# Ask whether to revert now; otherwise leave the state for a later revert.
cdb_prompt_revert_db() {
    [ -f $CDB_TEST_DB_STATE_FILE ] || { cdb_revert_db; return; }
    printf "$1 [Y/n] "
    read -r revert_response
    case "$revert_response" in
        [Nn]*)
            echo "The test database remains installed as $CDB_TEST_DB_NAME."
            cdb_revert_hint
            ;;
        *) cdb_revert_db ;;
    esac
}
