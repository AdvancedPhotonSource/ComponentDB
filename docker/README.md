# ComponentDB Docker layout

## Prerequisites

Docker and Docker Compose are required. The Docker build is a multi-stage build: it compiles the existing NetBeans/Ant portal and then creates the Payara runtime image.

The Docker image packages the existing legacy Payara portal; it does not migrate it to Spring Boot yet.

## Full stack

```sh
cd docker
cp .env.example .env
docker compose up -d --build --wait
```

Open `http://localhost:8080/cdb/`. The Payara administration interface is available on `http://localhost:4848/` only within your Docker network policy and is not configured for secure remote administration.

The default `.env.example` seeds a development login for local-only use (`cdb/cdb`). Override it before using any shared host, VM, tunnel, or remote environment.

## Database only

```sh
cd docker/mariadb
cp .env.example .env
docker compose up -d --wait
```

## Profiles and data

- `CDB_DB_PROFILE=clean` loads static and clean seed data.
- `CDB_DB_PROFILE=test` loads static and test fixture data.
- Local portal login seeding is enabled by default in `.env.example` for `cdb/cdb`; override `CDB_LOCAL_ADMIN_PASSWORD_HASH` to change it.
- MariaDB and portal data use named volumes.
- Reset everything with `docker compose down -v` before starting again.

## Local admin login

The default `.env.example` seeds a development local password for `cdb/cdb`.
Treat this as local-only convenience and change it for any non-local deployment.
If you want a different password, generate a new hash:

```sh
python3 -c "import hashlib,base64,random,string; pw='cdb'; salt=''.join(random.choice(string.ascii_letters+string.digits) for _ in range(4)); h=base64.b64encode(hashlib.pbkdf2_hmac('sha1', pw.encode(), salt.encode(), 1003, 24)).decode(); print(salt+'$'+h)"
```

When setting `CDB_LOCAL_ADMIN_PASSWORD_HASH` in `.env`, escape the delimiter as `$$` (Compose interpolation), for example `salt$$base64`.

Set the escaped output in `.env`, then recreate volumes:

```sh
docker compose down -v
docker compose up -d --build --wait
```

## Verify

```sh
docker compose exec mariadb mariadb -ucdb -pcdb cdb -e "SHOW TABLES;"
docker compose ps
curl -fsS http://localhost:8080/cdb/
```

## Backup

```sh
docker compose exec mariadb mariadb-dump -uroot -pchange-me cdb > cdb-backup.sql
```

Replace `change-me` with `CDB_DB_ROOT_PASSWORD`.

## Restore

```sh
docker compose exec -T mariadb mariadb -uroot -pchange-me cdb < cdb-backup.sql
```

## Important

This first containerization intentionally preserves the current Ant, JSF/PrimeFaces, JAX-RS, EclipseLink, EJB, and Payara architecture. Plugin generated files are produced using the existing `tools/developer_tools/cdb_plugins/update_plugin_generated_files.py` workflow in the builder image.

MQTT packaging behavior follows the project build metadata, and the Docker image build does not mutate MQTT libraries in the WAR.

Replace the Dockerfile runtime later in each migration checkpoint rather than mixing containerization and application rewrites.
