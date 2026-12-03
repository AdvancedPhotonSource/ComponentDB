# ComponentDB MariaDB container

This Compose project provides a clean MariaDB 10.5.22 database for CDB development.

## Start

```sh
cp docker/mariadb/.env.example docker/mariadb/.env
cd docker/mariadb
docker compose up -d --wait
```

The default profile loads `db/sql/static` and `db/sql/clean`. Set `CDB_DB_PROFILE=test` for Selenium/API fixture data.

Local login seeding is enabled by default in `.env.example` for `cdb/cdb`.
This is intended for localhost development only; override `CDB_LOCAL_ADMIN_PASSWORD_HASH` (and optionally `CDB_LOCAL_ADMIN_USERNAME`) for shared or remote environments.
In Compose env files, escape the hash delimiter as `$$` (for example `salt$$base64`).

Generate a compatible hash with:

```sh
python3 -c "import hashlib,base64,random,string; pw='cdb'; salt=''.join(random.choice(string.ascii_letters+string.digits) for _ in range(4)); h=base64.b64encode(hashlib.pbkdf2_hmac('sha1', pw.encode(), salt.encode(), 1003, 24)).decode(); print(salt+'$'+h)"
```

## Verify

```sh
docker compose exec mariadb mariadb -ucdb -pcdb cdb -e "SHOW TABLES;"
docker compose exec mariadb mariadb -uroot -pchange-me -e "SELECT VERSION();"
```

Replace `change-me` if `CDB_DB_ROOT_PASSWORD` was changed.

## Backup and restore

```sh
docker compose exec mariadb mariadb-dump -uroot -p<root-password> cdb > cdb-backup.sql
docker compose exec -T mariadb mariadb -uroot -p<root-password> cdb < cdb-backup.sql
```

## Reset

```sh
docker compose down -v
docker compose up -d --wait
```
