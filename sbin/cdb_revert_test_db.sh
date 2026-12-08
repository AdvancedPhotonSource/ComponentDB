#!/bin/bash

# Copyright (c) UChicago Argonne, LLC. All rights reserved.
# See LICENSE file.

#
# Script to revert to the database preserved by cdb_test_db.sh or cdb_test.sh.
#
# Usage:
#
# $0
#

MY_DIR=`cd \`dirname $0\` && pwd`
. $MY_DIR/lib/cdb_test_db_lib.sh

if [ ! -f $CDB_TEST_DB_STATE_FILE ]; then
    echo "No preserved database recorded ($CDB_TEST_DB_STATE_FILE); nothing to revert."
    exit 0
fi
cat $CDB_TEST_DB_STATE_FILE
cdb_read_db_password
cdb_revert_db || exit 1
