#!/bin/bash

# Copyright (c) UChicago Argonne, LLC. All rights reserved.
# See LICENSE file.


#
# Script used for updating the SSL certificates the application runs on
#
# Usage:
#
# $0 KEY_FILE CRT_FILE
#

CALL_DIR=`pwd`
MY_DIR=`dirname $0` && cd $MY_DIR && MY_DIR=`pwd`
if [ -z "${CDB_ROOT_DIR}" ]; then
    CDB_ROOT_DIR=$MY_DIR/..
fi
cd $CALL_DIR
CDB_ENV_FILE=${CDB_ROOT_DIR}/setup.sh
if [ ! -f ${CDB_ENV_FILE} ]; then
    echo "Environment file ${CDB_ENV_FILE} does not exist."
    exit 2
fi
. ${CDB_ENV_FILE} > /dev/null
GLASSFISH_DIR=$CDB_GLASSFISH_DIR
. $CDB_ROOT_DIR/sbin/cdb_asadmin_env.sh

if [ ! -z "$1" ]; then
    KEY_FILE=$1
else
    echo "Please provide a key file input."
    exit 2
fi

if [ ! -z "$2" ]; then
    CRT_FILE=$2
else
    >&2 echo "Please provide a crt file input."
    exit 2
fi

echo -n "Please enter the master password for glassfish: "
read -s masterPassword
echo ""; 

if [ -z "$masterPassword" ]; then
    >&2 echo "A master password must be provided"
    exit 2
fi

CDB_DOMAIN_NAME=production
GLASSFISH_CONFIG_DIR=$CDB_GLASSFISH_DIR/glassfish/domains/$CDB_DOMAIN_NAME/config
# Payara 6+ uses a PKCS12 keystore; Payara 5 used JKS.
if [ -f $GLASSFISH_CONFIG_DIR/keystore.p12 ]; then
    GLASSFISH_KEYSTORE_PATH=$GLASSFISH_CONFIG_DIR/keystore.p12
    GLASSFISH_KEYSTORE_TYPE=pkcs12
else
    GLASSFISH_KEYSTORE_PATH=$GLASSFISH_CONFIG_DIR/keystore.jks
    GLASSFISH_KEYSTORE_TYPE=jks
fi

KEYTOOL_CMD=$AS_JAVA/bin/keytool
# Pass the password via env so it doesn't show up in ps output.
export CDB_SSL_MASTER_PASSWORD="$masterPassword"

# Test entered password
if ! $KEYTOOL_CMD -list -keystore $GLASSFISH_KEYSTORE_PATH -storepass:env CDB_SSL_MASTER_PASSWORD > /dev/null; then
    >&2 echo "The password entered was incorrect"
    exit 2
fi

SSL_ALIAS="cdbcert"
# Private, unpredictable temp file: it holds the private key.
PKCS12_CERT_STORE=`mktemp /tmp/cdbcert.XXXXXX` || exit 1
chmod 600 $PKCS12_CERT_STORE
trap "rm -f $PKCS12_CERT_STORE" EXIT

echo "Creating temporary keystore"
openssl pkcs12 -export -in $CRT_FILE -inkey $KEY_FILE -out $PKCS12_CERT_STORE -name $SSL_ALIAS \
    -passout env:CDB_SSL_MASTER_PASSWORD || exit 1

# Replace a previously imported certificate, if any.
if $KEYTOOL_CMD -list -alias $SSL_ALIAS -keystore $GLASSFISH_KEYSTORE_PATH -storepass:env CDB_SSL_MASTER_PASSWORD > /dev/null 2>&1; then
    $KEYTOOL_CMD -delete -alias $SSL_ALIAS -keystore $GLASSFISH_KEYSTORE_PATH -storepass:env CDB_SSL_MASTER_PASSWORD || exit 1
fi

$KEYTOOL_CMD -importkeystore -noprompt \
    -srckeystore $PKCS12_CERT_STORE \
    -srcstoretype pkcs12 \
    -srcstorepass:env CDB_SSL_MASTER_PASSWORD \
    -deststoretype $GLASSFISH_KEYSTORE_TYPE \
    -destkeystore $GLASSFISH_KEYSTORE_PATH \
    -deststorepass:env CDB_SSL_MASTER_PASSWORD || exit 1

# start-domain on an already running domain launches a second instance that hangs; only start if stopped.
if ! $ASADMIN_CMD list-domains 2>/dev/null | grep -q "^$CDB_DOMAIN_NAME running"; then
    $ASADMIN_CMD start-domain $CDB_DOMAIN_NAME || exit 1
fi

$ASADMIN_CMD set configs.config.server-config.network-config.protocols.protocol.http-listener-2.ssl.cert-nickname=$SSL_ALIAS || exit 1

# Restart so the listener picks up the new certificate.
$ASADMIN_CMD restart-domain $CDB_DOMAIN_NAME || exit 1
echo "SSL certificate $SSL_ALIAS installed."
