# Troubleshooting

- [Managing Payara](#managing-payara)
- [Unexpected dropped connections (disable HTTP/2)](#unexpected-dropped-connections-disable-http2)

## Managing Payara

```sh
# Navigate to the ComponentDB distribution directory. 

# Viewing logs
tail -f ../support-`hostname -s`/payara/$CDB_HOST_ARCH/glassfish/domains/production/logs/server.log

# Restart payara server
./etc/init.d/cdb-glassfish restart
```

## Unexpected dropped connections (disable HTTP/2)

If browsers or clients sometimes lose the connection to the portal for no clear reason, try disabling HTTP/2 on the Payara listeners (the connection falls back to HTTP/1.1):

```sh
# Navigate to the ComponentDB distribution directory and source setup.sh.
ASADMIN="$CDB_GLASSFISH_DIR/bin/asadmin --user admin --passwordfile $CDB_BELY_SUPPORT_GLASSFISH_ADMIN_PASSWORD_FILE"
$ASADMIN set configs.config.server-config.network-config.protocols.protocol.http-listener-1.http.http2-enabled=false
$ASADMIN set configs.config.server-config.network-config.protocols.protocol.http-listener-2.http.http2-enabled=false
./etc/init.d/cdb-glassfish restart
```

To undo it, run the same `set` commands with `=true`.
