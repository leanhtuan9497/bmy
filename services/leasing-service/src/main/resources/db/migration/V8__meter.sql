-- Đồng hồ điện, nước của phòng và các lần đọc (kế hoạch 2c, việc 4; bản thiết kế 7.2, Q-18, Q-55).
-- unit_id không có khóa ngoại: bản sao phòng không có khóa ngoại (Q-45 mục 9).
create table meter (
    id         uuid    primary key,
    unit_id    uuid    not null,
    type       text    not null check (type in ('ELECTRICITY', 'WATER')),
    label      text    not null,
    active     boolean not null default true,
    version    bigint  not null,
    created_at timestamptz not null,
    created_by text    not null,
    updated_at timestamptz not null,
    updated_by text    not null
);

-- Một phòng chỉ có một đồng hồ đang dùng mỗi loại; đồng hồ đã ngừng thì không tính.
create unique index meter_unit_type_uq on meter (unit_id, type) where active;

-- Một lần đọc. MOVE_IN: chỉ số lúc nhận phòng của một hợp đồng, mốc tính của kỳ đầu (Q-55). PERIOD: chỉ số của một kỳ
-- tính phí (kế hoạch 2c, việc 5). Chỉ số là số nguyên (Q-18). Thay đồng hồ ghi cả chỉ số cuối của đồng hồ cũ và chỉ số
-- đầu của đồng hồ mới. usage là lượng dùng so với lần đọc trước, null với MOVE_IN.
create table meter_reading (
    id                   uuid    primary key,
    meter_id             uuid    not null references meter (id),
    kind                 text    not null,
    contract_id          uuid    references contract (id),
    period_id            uuid    references billing_period (id),
    reading_date         date    not null,
    value                bigint  not null check (value >= 0),
    replaced             boolean not null default false,
    old_final_value      bigint  check (old_final_value >= 0),
    new_start_value      bigint  check (new_start_value >= 0),
    usage                bigint  check (usage >= 0),
    anomaly              boolean not null default false,
    anomaly_confirmed_by text,
    anomaly_confirmed_at timestamptz,
    photo_file_id        uuid    references stored_file (id) on delete set null,
    version              bigint  not null,
    created_at           timestamptz not null,
    created_by           text    not null,
    updated_at           timestamptz not null,
    updated_by           text    not null,
    constraint meter_reading_kind_ck check (
        (kind = 'MOVE_IN' and contract_id is not null and period_id is null and usage is null and not replaced)
        or (kind = 'PERIOD' and period_id is not null)),
    constraint meter_reading_replaced_ck check (
        replaced = (old_final_value is not null and new_start_value is not null)
        and (old_final_value is null) = (new_start_value is null)),
    constraint meter_reading_anomaly_ck check (
        (anomaly_confirmed_by is null) = (anomaly_confirmed_at is null)
        and (anomaly_confirmed_by is null or anomaly)),
    constraint meter_reading_period_uq unique (meter_id, period_id)
);

create unique index meter_reading_move_in_uq on meter_reading (meter_id, contract_id) where kind = 'MOVE_IN';
create index meter_reading_contract_idx on meter_reading (contract_id) where kind = 'MOVE_IN';
create index meter_reading_meter_date_idx on meter_reading (meter_id, reading_date desc);

-- Ảnh đồng hồ là tệp loại meter-photo, chủ thể là một lần đọc (stored_file, V3).
alter table stored_file drop constraint stored_file_kind_check;
alter table stored_file add constraint stored_file_kind_check
    check (kind in ('id-photo', 'contract-file', 'meter-photo'));
alter table stored_file drop constraint stored_file_owner_type_check;
alter table stored_file add constraint stored_file_owner_type_check
    check (owner_type in ('TENANT', 'CONTRACT', 'METER_READING'));
