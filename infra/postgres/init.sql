-- Chạy một lần khi khởi tạo volume. Được gọi từ init.sh, mật khẩu truyền qua biến psql.
-- Mỗi dịch vụ: một tài khoản và một database cùng tên; chỉ tài khoản đó vào được.
\set ON_ERROR_STOP on

CREATE ROLE property_db      LOGIN PASSWORD :'property_pw';
CREATE ROLE leasing_db       LOGIN PASSWORD :'leasing_pw';
CREATE ROLE finance_db       LOGIN PASSWORD :'finance_pw';
CREATE ROLE notification_db  LOGIN PASSWORD :'notification_pw';
CREATE ROLE maintenance_db   LOGIN PASSWORD :'maintenance_pw';
CREATE ROLE keycloak_db      LOGIN PASSWORD :'keycloak_pw';

CREATE DATABASE property_db      OWNER property_db      ENCODING 'UTF8';
CREATE DATABASE leasing_db       OWNER leasing_db       ENCODING 'UTF8';
CREATE DATABASE finance_db       OWNER finance_db       ENCODING 'UTF8';
CREATE DATABASE notification_db  OWNER notification_db  ENCODING 'UTF8';
CREATE DATABASE maintenance_db   OWNER maintenance_db   ENCODING 'UTF8';
CREATE DATABASE keycloak_db      OWNER keycloak_db      ENCODING 'UTF8';

-- Không cho tài khoản khác vào database không thuộc về mình.
REVOKE CONNECT ON DATABASE property_db, leasing_db, finance_db, notification_db, maintenance_db, keycloak_db FROM PUBLIC;
