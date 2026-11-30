#!/bin/bash

# Copyright (c) UChicago Argonne, LLC. All rights reserved.
# See LICENSE file.

#
# Sourced by sbin scripts after setup.sh and GLASSFISH_DIR are set.
# Defines ASADMIN_CMD authenticated with the per-deployment admin password file,
# so nothing depends on ~/.gfclient (shared across hosts on a shared home).
#

if [ -z "$GLASSFISH_DIR" ]; then
    >&2 echo "GLASSFISH_DIR is not set."
    exit 1
fi

if [ -z "$CDB_GLASSFISH_ADMIN_PASSWORD_FILE" ]; then
    >&2 echo "CDB_GLASSFISH_ADMIN_PASSWORD_FILE is not set; source setup.sh first."
    exit 1
fi

if [ ! -f "$CDB_GLASSFISH_ADMIN_PASSWORD_FILE" ]; then
    >&2 echo "Payara admin password file $CDB_GLASSFISH_ADMIN_PASSWORD_FILE not found."
    >&2 echo "It is created by 'make support'; to create it manually:"
    >&2 echo "    (umask 077 && printf 'AS_ADMIN_PASSWORD=%s\\n' '<admin password>' > $CDB_GLASSFISH_ADMIN_PASSWORD_FILE)"
    exit 1
fi

ASADMIN_CMD="$GLASSFISH_DIR/bin/asadmin --user admin --passwordfile $CDB_GLASSFISH_ADMIN_PASSWORD_FILE"
