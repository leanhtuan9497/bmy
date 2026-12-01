-- Số dư mở đầu của hợp đồng nhập từ bên ngoài (kế hoạch 2e, việc 1; Q-32, Q-34): cọc đang giữ, nợ tồn đầu kỳ và ngày
-- tiền thuê đã đóng tới. Một hợp đồng nhiều nhất một dòng. version là aggregateVersion của OpeningBalanceUpserted,
-- bộ đếm riêng của số dư (không phải của hợp đồng). Các ràng buộc lặp lại quy tắc của dịch vụ làm chỗ dựa cuối.
create table opening_balance (
    contract_id       uuid        primary key references contract (id),
    deposit_held_vnd  bigint      not null,
    opening_debt_vnd  bigint      not null,
    debt_description  varchar(500),
    rent_paid_through date        not null,
    status            text        not null,
    version           bigint      not null,
    created_at        timestamptz not null,
    created_by        text        not null,
    updated_at        timestamptz not null,
    updated_by        text        not null,
    constraint opening_balance_deposit_ck check (deposit_held_vnd >= 0),
    constraint opening_balance_debt_ck check (opening_debt_vnd >= 0),
    constraint opening_balance_debt_description_ck check (
        opening_debt_vnd = 0 or (debt_description is not null and btrim(debt_description) <> '')),
    constraint opening_balance_status_ck check (status in ('ACTIVE', 'CANCELLED'))
);

-- Hợp đồng nhập từ bên ngoài (Q-32): chỉ đánh dấu để màn hình và báo cáo phân biệt; không đổi cách tính.
alter table contract add column imported boolean not null default false;
