#!/bin/bash

# Copyright (c) UChicago Argonne, LLC. All rights reserved.
# See LICENSE file.

# Sourced by cdb_install_support*.sh (needs CDB_ROOT_DIR and CDB_SUPPORT_DIR).
# support/ is the cdb-bely-support submodule; cdb_copy_support fetches it if needed
# and copies it into $CDB_SUPPORT_DIR.

cdb_fetch_support() {
    local supportSrc=$CDB_ROOT_DIR/support
    local pin=`cat $CDB_ROOT_DIR/etc/support.version 2>/dev/null`
    local url=""

    if [ ! -f $supportSrc/bin/versions.sh ]; then
        if ! command -v git > /dev/null 2>&1; then
            echo "ERROR: $supportSrc is empty and git is not installed to fetch it."
            return 1
        fi
        if [ -e $CDB_ROOT_DIR/.git ]; then
            echo "Initializing support/ submodule (git submodule update --init support)"
            git -C $CDB_ROOT_DIR submodule update --init support || return 1
        else
            # Tarballs (git archive) leave submodules empty and drop the pinned SHA, hence etc/support.version.
            url=`git config -f $CDB_ROOT_DIR/.gitmodules submodule.support.url 2>/dev/null`
            if [ -z "$url" ] || [ -z "$pin" ]; then
                echo "ERROR: cannot fetch support/: need submodule.support.url in .gitmodules and a tag in etc/support.version."
                return 1
            fi
            echo "Fetching support $pin from $url"
            rmdir $supportSrc 2> /dev/null
            git -c advice.detachedHead=false clone -q --depth 1 --branch $pin $url $supportSrc || return 1
        fi
    fi

    if [ ! -f $supportSrc/bin/versions.sh ]; then
        echo "ERROR: $supportSrc/bin/versions.sh is missing; get cdb-bely-support ${pin:-<tag>} into $supportSrc."
        return 1
    fi

    # Catch a submodule bump that forgot to update etc/support.version.
    if [ -e $supportSrc/.git ] && [ -n "$pin" ]; then
        local tag=`git -C $supportSrc describe --tags --exact-match 2>/dev/null`
        if [ "$tag" != "$pin" ]; then
            echo "WARNING: support/ is at ${tag:-an untagged commit}, but etc/support.version says $pin."
        fi
    fi
}

cdb_copy_support() {
    cdb_fetch_support || exit 1
    echo "Copying $CDB_ROOT_DIR/support into $CDB_SUPPORT_DIR"
    mkdir -p $CDB_SUPPORT_DIR || exit 1
    # Skip the submodule's .git so support-<host> isn't mistaken for a git worktree;
    # copying contents (not the dir) lets re-runs refresh scripts instead of nesting a stale copy.
    (set -o pipefail; tar -C $CDB_ROOT_DIR/support --exclude=.git -cf - . | tar -C $CDB_SUPPORT_DIR -xf -) || exit 1
}
