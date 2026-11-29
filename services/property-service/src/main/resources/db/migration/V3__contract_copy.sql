-- Bản sao tối thiểu của hợp đồng (Q-47), cập nhật từ leasing.contract.upserted.v1. Dùng để chặn ngừng dùng phòng
-- hoặc cơ sở đang có hợp đồng. Không khóa ngoại tới unit hay property: tin có thể đến cho phòng chưa có ở đây
-- (Q-37: bên nhận không giả định bản sao cha đã có). Không chép dữ liệu khách thuê.
create table contract_copy (
    contract_id  uuid primary key,
    unit_id      uuid    not null,
    property_id  uuid    not null,
    -- DRAFT, DEPOSIT_PENDING, ACTIVE, NOTICE_GIVEN, ENDED, CANCELLED (theo leasing-service; không ràng buộc ở đây).
    status       text    not null,
    -- aggregateVersion của sự kiện đã áp dụng.
    version      bigint  not null,
    created_at   timestamptz not null,
    created_by   text        not null,
    updated_at   timestamptz not null,
    updated_by   text        not null
);

-- Kiểm "phòng đang có hợp đồng" và "cơ sở còn phòng đang có hợp đồng".
create index contract_copy_unit_idx on contract_copy (unit_id);
create index contract_copy_property_idx on contract_copy (property_id);
