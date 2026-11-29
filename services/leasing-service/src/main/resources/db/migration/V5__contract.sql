-- Hợp đồng (nháp ở việc 7; kích hoạt và các trạng thái sau ở việc 9, 10), người ở cùng, giai đoạn giá và ghi đè phí.
-- unit_id, property_id, owner_id không có khóa ngoại: bản sao của Tài sản không có khóa ngoại (Q-45 mục 9).
create table contract (
    id                      uuid primary key,
    unit_id                 uuid    not null,
    property_id             uuid    not null,
    owner_id                uuid    not null,
    tenant_id               uuid    not null references tenant (id),
    status                  text    not null check (status in ('DRAFT', 'ACTIVE', 'NOTICE_GIVEN', 'DEPOSIT_PENDING',
                                                               'ENDED', 'CANCELLED')),
    start_date              date    not null,
    end_date                date,
    move_out_date           date,
    deposit_vnd             bigint  not null check (deposit_vnd >= 0),
    schedule_kind           text    not null,
    due_day                 int,
    rent_timing             text    not null,
    issue_day               int     not null check (issue_day between 1 and 28),
    schedule_customized     boolean not null,
    fees_customized         boolean not null,
    residence_status        text    not null default 'NOT_REGISTERED'
                                    check (residence_status in ('NOT_REGISTERED', 'REGISTERED')),
    residence_registered_on date,
    activated_at            timestamptz,
    version                 bigint  not null,
    created_at              timestamptz not null,
    created_by              text    not null,
    updated_at              timestamptz not null,
    updated_by              text    not null,
    constraint contract_schedule_ck check (
        rent_timing in ('PREPAID', 'POSTPAID')
        and ((schedule_kind = 'FIXED_DAY' and due_day between 0 and 28)
          or (schedule_kind = 'START_DAY' and due_day is null))),
    constraint contract_dates_ck check (end_date is null or end_date >= start_date)
);

create index contract_unit_idx on contract (unit_id);
create index contract_tenant_idx on contract (tenant_id);
create index contract_property_status_idx on contract (property_id, status);

-- Người ở cùng (không tính người đứng tên). id_number là dữ liệu cá nhân: không vào sự kiện, không vào log (Q-44).
create table contract_occupant (
    id          uuid primary key,
    contract_id uuid not null references contract (id) on delete cascade,
    full_name   text not null,
    id_number   text,
    relation    text,
    position    int  not null,
    created_at  timestamptz not null,
    created_by  text not null,
    updated_at  timestamptz not null,
    updated_by  text not null
);

create index contract_occupant_contract_idx on contract_occupant (contract_id);

-- Giá thuê theo giai đoạn (7.2): giai đoạn đầu bắt đầu ở ngày bắt đầu hợp đồng.
create table rent_period (
    id             uuid primary key,
    contract_id    uuid   not null references contract (id) on delete cascade,
    effective_from date   not null,
    rent_vnd       bigint not null check (rent_vnd > 0),
    created_at     timestamptz not null,
    created_by     text   not null,
    updated_at     timestamptz not null,
    updated_by     text   not null,
    constraint rent_period_date_uq unique (contract_id, effective_from)
);

-- Ghi đè một khoản phí của cơ sở cho riêng hợp đồng (7.3). OVERRIDE: đổi số lượng (chỉ kiểu FIXED) và/hoặc đơn giá
-- (fee_rate.contract_fee_override_id, có ngày hiệu lực, Q-17); EXCLUDED: bỏ khoản phí.
create table contract_fee_override (
    id          uuid primary key,
    contract_id uuid not null references contract (id) on delete cascade,
    fee_item_id uuid not null references fee_item (id),
    mode        text not null check (mode in ('OVERRIDE', 'EXCLUDED')),
    quantity    int  check (quantity >= 0),
    created_at  timestamptz not null,
    created_by  text not null,
    updated_at  timestamptz not null,
    updated_by  text not null,
    constraint contract_fee_override_uq unique (contract_id, fee_item_id),
    constraint contract_fee_override_excluded_ck check (mode = 'OVERRIDE' or quantity is null)
);

-- Đơn giá ghi đè của hợp đồng nằm chung bảng fee_rate (R3): mỗi dòng thuộc đúng một trong hai chủ.
alter table fee_rate alter column fee_item_id drop not null;
alter table fee_rate add column contract_fee_override_id uuid
    references contract_fee_override (id) on delete cascade;
alter table fee_rate add constraint fee_rate_owner_ck
    check ((fee_item_id is null) <> (contract_fee_override_id is null));
alter table fee_rate add constraint fee_rate_override_date_uq unique (contract_fee_override_id, effective_from);
