FROM eclipse-temurin:25-jdk AS builder

ARG PAYARA_VERSION=7.2026.11
ARG ANT_VERSION=1.10.18

USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl unzip zip ca-certificates python3 \
    && rm -rf /var/lib/apt/lists/*

RUN curl -fsSL "https://repo1.maven.org/maven2/fish/payara/distributions/payara/${PAYARA_VERSION}/payara-${PAYARA_VERSION}.zip" -o /tmp/payara.zip \
    && unzip -q /tmp/payara.zip -d /opt \
    && mv /opt/payara* /opt/payara \
    && curl -fsSL "https://dlcdn.apache.org/ant/binaries/apache-ant-${ANT_VERSION}-bin.zip" -o /tmp/ant.zip \
    && unzip -q /tmp/ant.zip -d /opt \
    && mv /opt/apache-ant-* /opt/ant \
    && rm /tmp/payara.zip /tmp/ant.zip

WORKDIR /build
COPY src/java/CdbWebPortal /build/CdbWebPortal
COPY src/python /build/src/python
COPY tools/developer_tools/cdb_plugins /build/tools/developer_tools/cdb_plugins

RUN mkdir -p /build/CdbWebPortal/nbproject/private \
    /build/.cdb-install \
    /build/src/java \
    /build/src/python/cdb/cdb_web_service \
    && ln -sfn /build/CdbWebPortal /build/src/java/CdbWebPortal \
    && mkdir -p /build/src/java/CdbWebPortal/src/java/gov/anl/aps/cdb/portal/plugins \
    /build/src/java/CdbWebPortal/web/views/plugins

RUN CDB_ROOT_DIR=/build \
    CDB_INSTALL_DIR=/build/.cdb-install \
    PYTHONPATH=/build/src/python:/build/tools/developer_tools/cdb_plugins \
    python3 /build/tools/developer_tools/cdb_plugins/update_plugin_generated_files.py cdb 0 \
    && test -f /build/src/java/CdbWebPortal/src/java/gov/anl/aps/cdb/portal/plugins/support/PluginRegistrar.java \
    && test -f /build/src/java/CdbWebPortal/web/views/plugins/private/propertyInfoActionDialogs.xhtml

RUN printf 'j2ee.server.home=/opt/payara/glassfish\nj2ee.server.middleware=/opt/payara\n' > /build/CdbWebPortal/nbproject/private/private.properties \
    && sed 's?CDB_DATA_DIR?/cdb?g' /build/CdbWebPortal/web/WEB-INF/glassfish-web.xml.template > /build/CdbWebPortal/web/WEB-INF/glassfish-web.xml \
    && sed 's?CDB_DATA_DIR?/cdb?g' /build/CdbWebPortal/src/java/cdb.portal.properties.template > /build/CdbWebPortal/src/java/cdb.portal.properties \
    && sed 's?CDB_PROJECT_STAGE?Production?g' /build/CdbWebPortal/web/WEB-INF/web.xml.template > /build/CdbWebPortal/web/WEB-INF/web.xml

RUN cd /build/CdbWebPortal \
    && /opt/ant/bin/ant \
       -Dj2ee.server.home=/opt/payara/glassfish \
       -Dj2ee.server.middleware=/opt/payara \
       -Dlibs.CopyLibs.classpath=/build/CdbWebPortal/lib/org-netbeans-modules-java-j2seproject-copylibstask.jar \
       dist \
    && if unzip -l /build/CdbWebPortal/dist/CdbWebPortal.war | grep -q 'WEB-INF/lib/mqtt-jca-api-'; then \
         zip -d /build/CdbWebPortal/dist/CdbWebPortal.war 'WEB-INF/lib/mqtt-jca-api-*.jar'; \
       fi

FROM eclipse-temurin:25-jdk AS runtime

ARG PAYARA_VERSION=7.2026.11
ARG MARIADB_DRIVER_VERSION=3.1.0

USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl unzip ca-certificates \
    && rm -rf /var/lib/apt/lists/*

COPY --from=builder /opt/payara /opt/payara
COPY --from=builder /build/CdbWebPortal/dist/CdbWebPortal.war /opt/cdb/CdbWebPortal.war

RUN curl -fsSL "https://repo1.maven.org/maven2/org/mariadb/jdbc/mariadb-java-client/${MARIADB_DRIVER_VERSION}/mariadb-java-client-${MARIADB_DRIVER_VERSION}.jar" -o /opt/mariadb-java-client.jar \
    && chmod 0755 /opt/cdb/CdbWebPortal.war \
    && mkdir -p /cdb/propertyValue /cdb/log

COPY docker/portal/docker-entrypoint.sh /opt/cdb/docker-entrypoint.sh
RUN chmod 0755 /opt/cdb/docker-entrypoint.sh

ENV AS_JAVA=/opt/java/openjdk
ENV CDB_DB_HOST=mariadb
ENV CDB_DB_PORT=3306
ENV CDB_DB_NAME=cdb
ENV CDB_DB_USER=cdb
ENV CDB_DB_PASSWORD=cdb
ENV CDB_CONTEXT_ROOT=cdb
ENV CDB_DATA_DIR=/cdb
ENV PAYARA_DOMAIN=production

EXPOSE 8080 4848
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=12 \
  CMD curl -fsS "http://127.0.0.1:8080/${CDB_CONTEXT_ROOT}/" >/dev/null || exit 1

ENTRYPOINT ["/opt/cdb/docker-entrypoint.sh"]
