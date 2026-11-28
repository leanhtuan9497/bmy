create table property (
    id          uuid primary key,
    owner_id    uuid    not null references owner (id),
    name        text    not null,
    kind        text    not null check (kind in ('APARTMENT_BUILDING', 'VILLA')),
    address     text,
    active      boolean not null default true,
    version     bigint  not null default 0,
    created_at  timestamptz not null,
    created_by  text        not null,
    updated_at  timestamptz not null,
    updated_by  text        not null
);

-- Lọc theo chủ nhà; kiểm "chủ nhà còn cơ sở đang hoạt động" khi ngừng dùng chủ nhà.
create index property_owner_idx on property (owner_id);
-- Danh sách sắp theo tên.
create index property_name_idx on property (name);

create table unit (
    id               uuid primary key,
    property_id      uuid    not null references property (id),
    code             text    not null,
    -- Mã đã bỏ khoảng trắng hai đầu và đổi sang chữ hoa (dịch vụ tính), dùng để chống trùng.
    code_normalized  text    not null,
    name             text    not null,
    kind             text    not null check (kind in ('ROOM', 'WHOLE_VILLA')),
    floor            int,
    area_m2          numeric(8, 2),
    listed_rent_vnd  bigint  not null check (listed_rent_vnd >= 0),
    active           boolean not null default true,
    version          bigint  not null default 0,
    created_at       timestamptz not null,
    created_by       text        not null,
    updated_at       timestamptz not null,
    updated_by       text        not null
);

-- Chống trùng mã phòng trong một cơ sở (kể cả phòng đã ngừng dùng). Vi phạm → 409 UNIT_CODE_DUPLICATE.
-- Cũng phục vụ danh sách phòng của một cơ sở và kiểm "cơ sở còn phòng đang dùng".
create unique index unit_property_code_uq on unit (property_id, code_normalized);
-- Villa cho thuê nguyên căn: mỗi cơ sở có nhiều nhất một đơn vị WHOLE_VILLA đang dùng.
-- Vi phạm → 409 VILLA_ALREADY_HAS_UNIT.
create unique index unit_villa_single_active_uq on unit (property_id) where kind = 'WHOLE_VILLA' and active;

create table unit_item (
    id          uuid primary key,
    unit_id     uuid not null references unit (id) on delete cascade,
    -- Thứ tự trong danh sách gửi lên (0, 1, 2...), để đọc lại đúng thứ tự.
    sort_order  int  not null check (sort_order >= 0),
    name        text not null,
    quantity    int  not null check (quantity > 0),
    condition   text,
    created_at  timestamptz not null,
    created_by  text        not null,
    updated_at  timestamptz not null,
    updated_by  text        not null
);

create index unit_item_unit_idx on unit_item (unit_id, sort_order);
