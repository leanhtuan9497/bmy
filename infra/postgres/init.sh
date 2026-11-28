#!/bin/sh
# Docker chỉ chạy tệp .sql thuần, không thay biến môi trường; nên bọc init.sql để truyền mật khẩu từ .env.
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
  -v property_pw="$PROPERTY_DB_PASSWORD" \
  -v leasing_pw="$LEASING_DB_PASSWORD" \
  -v finance_pw="$FINANCE_DB_PASSWORD" \
  -v notification_pw="$NOTIFICATION_DB_PASSWORD" \
  -v maintenance_pw="$MAINTENANCE_DB_PASSWORD" \
  -v keycloak_pw="$KEYCLOAK_DB_PASSWORD" \
  -f /sql/init.sql
