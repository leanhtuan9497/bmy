-- Tệp đính kèm (ảnh giấy tờ của khách; tệp hợp đồng ở việc 11). Tệp nằm ở kho S3, đây là bản ghi trỏ tới nó.
-- PENDING: đã ký đường tải lên, chưa báo xong; bản ghi quá 24 giờ bị dọn cùng tệp trên kho.
-- owner_id không có khóa ngoại vì trỏ tới hai bảng tùy owner_type; mã kiểm chủ thể tồn tại khi xin tải lên.
create table stored_file (
    id           uuid primary key,
    object_key   text   not null unique,
    kind         text   not null check (kind in ('id-photo', 'contract-file')),
    owner_type   text   not null check (owner_type in ('TENANT', 'CONTRACT')),
    owner_id     uuid   not null,
    label        text   check (label in ('SIGNED_CONTRACT', 'APPENDIX', 'OTHER')),
    content_type text   not null,
    size_bytes   bigint not null check (size_bytes > 0),
    status       text   not null check (status in ('PENDING', 'ATTACHED')),
    attached_at  timestamptz,
    created_at   timestamptz not null,
    created_by   text   not null,
    updated_at   timestamptz not null,
    updated_by   text   not null
);

create index stored_file_owner_idx on stored_file (owner_type, owner_id);
create index stored_file_status_created_idx on stored_file (status, created_at);
