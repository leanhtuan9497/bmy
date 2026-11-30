-- Biên bản bàn giao (kế hoạch 2d, việc 3; 8.1 bước 4, 8.5 bước 2, Q-13, Q-48). Mỗi hợp đồng có tối đa một biên bản
-- chính mỗi loại; sau khi khóa chỉ lập thêm phụ lục (parent_id trỏ biên bản chính). signature_file_id là tệp chữ ký
-- (việc 4 ghi); khóa cần chữ ký hoặc ghi chú khóa. Không phát sự kiện, không đổi dòng hợp đồng.
create table handover (
    id                uuid        primary key,
    contract_id       uuid        not null references contract (id),
    kind              text        not null,
    parent_id         uuid        references handover (id),
    status            text        not null,
    performed_on      date        not null,
    notes             text,
    signature_file_id uuid        references stored_file (id),
    locked_at         timestamptz,
    locked_by         text,
    lock_note         text,
    items_revision    int         not null default 0,
    version          bigint      not null,
    created_at        timestamptz not null,
    created_by        text        not null,
    updated_at        timestamptz not null,
    updated_by        text        not null,
    constraint handover_kind_ck check (kind in ('CHECK_IN', 'CHECK_OUT')),
    constraint handover_status_ck check (status in ('DRAFT', 'LOCKED')),
    constraint handover_lock_ck check (status <> 'LOCKED'
        or (locked_at is not null and (signature_file_id is not null
            or (lock_note is not null and btrim(lock_note) <> ''))))
);

create unique index handover_main_uq on handover (contract_id, kind) where parent_id is null;
create index handover_contract_idx on handover (contract_id);
create index handover_parent_idx on handover (parent_id);

create table handover_item (
    id          uuid        primary key,
    handover_id uuid        not null references handover (id) on delete cascade,
    position    int         not null,
    area        text,
    name        text        not null,
    quantity    int         not null,
    condition   text,
    note        text,
    created_at  timestamptz not null,
    created_by  text        not null,
    updated_at  timestamptz not null,
    updated_by  text        not null,
    constraint handover_item_quantity_ck check (quantity >= 0),
    constraint handover_item_name_ck check (btrim(name) <> '')
);

create index handover_item_handover_idx on handover_item (handover_id, position);
