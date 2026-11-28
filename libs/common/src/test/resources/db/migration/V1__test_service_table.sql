-- Migration của "dịch vụ thử" TestApplication: kiểm lượt Flyway của dịch vụ vẫn chạy từ V1
-- sau khi lượt Flyway chung đã tạo bảng trong cùng schema.
create table test_service_item (
    id uuid primary key,
    name text not null
);

-- Bảng của thực thể thử AuditedThing (kiểm Auditable tự điền bốn cột kiểm toán).
create table audited_thing (
    id uuid primary key,
    name text not null,
    created_at timestamptz not null,
    created_by text not null,
    updated_at timestamptz not null,
    updated_by text not null
);
