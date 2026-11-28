-- Migration của "dịch vụ thử" TestApplication: kiểm lượt Flyway của dịch vụ vẫn chạy từ V1
-- sau khi lượt Flyway chung đã tạo bảng trong cùng schema.
create table test_service_item (
    id uuid primary key,
    name text not null
);
