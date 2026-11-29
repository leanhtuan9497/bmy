-- Kỳ đọc đồng hồ của một cơ sở (Q-04, Q-10). Kế hoạch 2c mở, chốt kỳ và ghi bảng này; ở 2b bộ tính hóa đơn đầu
-- chỉ đọc "kỳ nào đã chốt" (Q-13). property_id không có khóa ngoại sang property_copy, như property_settings.
create table billing_period (
    id               uuid   primary key,
    property_id      uuid   not null,
    period_month     text   not null check (period_month ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    reading_date     date   not null,
    status           text   not null check (status in ('OPEN', 'CLOSED')),
    closed_at        timestamptz,
    receivable_count int    check (receivable_count >= 0),
    version          bigint not null,
    created_at       timestamptz not null,
    created_by       text   not null,
    updated_at       timestamptz not null,
    updated_by       text   not null,
    constraint billing_period_month_uq unique (property_id, period_month),
    constraint billing_period_closed_ck check ((status = 'CLOSED') = (closed_at is not null))
);
