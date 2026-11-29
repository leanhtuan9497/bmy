-- Cài đặt cơ sở (ngày đọc đồng hồ, lịch đóng tiền mặc định) và cấu hình phí có ngày hiệu lực.
-- property_id không có khóa ngoại sang property_copy: bản sao có thể về sau cài đặt (service kiểm khi ghi).
create table property_settings (
    property_id   uuid primary key,
    reading_day   int    not null check (reading_day between 1 and 28),
    schedule_kind text   not null,
    due_day       int,
    rent_timing   text   not null,
    issue_day     int    not null check (issue_day between 1 and 28),
    version       bigint not null,
    created_at    timestamptz not null,
    created_by    text   not null,
    updated_at    timestamptz not null,
    updated_by    text   not null,
    constraint property_settings_schedule_ck check (
        rent_timing in ('PREPAID', 'POSTPAID')
        and ((schedule_kind = 'FIXED_DAY' and due_day between 0 and 28)
          or (schedule_kind = 'START_DAY' and due_day is null)))
);

create table fee_item (
    id               uuid primary key,
    property_id      uuid   not null,
    name             text   not null,
    kind             text   not null check (kind in ('METERED_TIERED', 'METERED_FLAT', 'PER_HEAD', 'FIXED')),
    meter_type       text   check (meter_type in ('ELECTRICITY', 'WATER')),
    default_quantity int    not null default 1 check (default_quantity >= 0),
    ended_on         date,
    version          bigint not null,
    created_at       timestamptz not null,
    created_by       text   not null,
    updated_at       timestamptz not null,
    updated_by       text   not null,
    constraint fee_item_meter_ck check ((kind in ('METERED_TIERED', 'METERED_FLAT')) = (meter_type is not null))
);

-- Tên khoản phí duy nhất trong cơ sở, không phân biệt hoa thường, chỉ tính các khoản chưa ngừng.
create unique index fee_item_name_uq on fee_item (property_id, lower(name)) where ended_on is null;

-- fee_item_id not null ở bản này; việc 7 (giá ghi đè của hợp đồng) thêm contract_fee_override_id và nới cột.
create table fee_rate (
    id             uuid primary key,
    fee_item_id    uuid   not null references fee_item (id),
    effective_from date   not null,
    unit_price_vnd bigint check (unit_price_vnd >= 0),
    tiers          jsonb,
    created_at     timestamptz not null,
    created_by     text   not null,
    updated_at     timestamptz not null,
    updated_by     text   not null,
    constraint fee_rate_price_ck check ((unit_price_vnd is null) <> (tiers is null)),
    constraint fee_rate_date_uq unique (fee_item_id, effective_from)
);
