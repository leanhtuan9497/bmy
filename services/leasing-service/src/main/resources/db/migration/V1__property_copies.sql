-- Bản sao dữ liệu của property-service, cập nhật từ sự kiện. Không có khóa ngoại giữa các bảng:
-- tin của con có thể đến trước tin của cha (Q-37, Q-45 mục 9). Mỗi bảng một cột version cho đúng một loại sự kiện.
create table owner_copy (
    id          uuid primary key,
    name        text    not null,
    kind        text    not null,
    active      boolean not null,
    version     bigint  not null,
    created_at  timestamptz not null,
    created_by  text        not null,
    updated_at  timestamptz not null,
    updated_by  text        not null
);

create table property_copy (
    id          uuid primary key,
    owner_id    uuid    not null,
    name        text    not null,
    kind        text    not null,
    address     text,
    active      boolean not null,
    version     bigint  not null,
    created_at  timestamptz not null,
    created_by  text        not null,
    updated_at  timestamptz not null,
    updated_by  text        not null
);

create index property_copy_owner_idx on property_copy (owner_id);

create table unit_copy (
    id               uuid primary key,
    property_id      uuid    not null,
    owner_id         uuid    not null,
    code             text    not null,
    name             text    not null,
    kind             text    not null,
    listed_rent_vnd  bigint  not null,
    active           boolean not null,
    version          bigint  not null,
    created_at       timestamptz not null,
    created_by       text        not null,
    updated_at       timestamptz not null,
    updated_by       text        not null
);

create index unit_copy_property_idx on unit_copy (property_id, code);

-- Đồ đạc của phòng: sự kiện riêng (UnitItemsReplaced), số phiên bản riêng dù chung dãy số với phòng.
create table unit_items_copy (
    unit_id     uuid primary key,
    items       jsonb   not null,
    version     bigint  not null,
    created_at  timestamptz not null,
    created_by  text        not null,
    updated_at  timestamptz not null,
    updated_by  text        not null
);
