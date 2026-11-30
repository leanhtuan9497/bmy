-- Khoản phát sinh của một hợp đồng trong một kỳ (kế hoạch 2c, việc 6; Q-21, Q-34).
-- ticket_id là mã sự cố của maintenance-service, không có khóa ngoại (dịch vụ khác giữ).
create table one_off_charge (
    id          uuid    primary key,
    contract_id uuid    not null references contract (id),
    period_id   uuid    not null references billing_period (id),
    kind        text    not null,
    description text    not null,
    amount_vnd  bigint  not null,
    reason      text,
    ticket_id   uuid,
    version     bigint  not null,
    created_at  timestamptz not null,
    created_by  text    not null,
    updated_at  timestamptz not null,
    updated_by  text    not null,
    constraint one_off_charge_kind_ck check (kind in ('ONE_OFF', 'DEPOSIT_TOPUP', 'ADJUSTMENT')),
    constraint one_off_charge_amount_ck check (amount_vnd <> 0),
    constraint one_off_charge_deposit_topup_ck check (kind <> 'DEPOSIT_TOPUP' or amount_vnd > 0),
    constraint one_off_charge_reason_ck check (amount_vnd > 0 or (reason is not null and btrim(reason) <> ''))
);

create index one_off_charge_period_idx on one_off_charge (period_id);
create index one_off_charge_contract_idx on one_off_charge (contract_id);
