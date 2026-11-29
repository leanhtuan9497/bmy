-- Kích hoạt hợp đồng (kế hoạch 2b, việc 9): lịch chiếm chỗ (7.2, 8.1 bước 2) và bản tính khoản phải thu (Q-06, Q-12,
-- Q-13). btree_gist cho phép "=" trên uuid trong ràng buộc loại trừ; là extension tin cậy (PostgreSQL 13 trở lên),
-- chủ database (leasing_db) tự tạo được, không cần quyền siêu người dùng.
create extension if not exists btree_gist;

-- Lịch chiếm chỗ: mỗi dòng một phòng, một khoảng ngày, một nguồn (hiện chỉ hợp đồng; sau này booking, khóa bảo trì).
-- Khoảng lưu dạng [ngày bắt đầu, ngày kết thúc + 1); không thời hạn là [ngày bắt đầu, infinity).
-- unit_id, source_id không có khóa ngoại (bản sao phòng không có khóa ngoại, Q-45 mục 9; nguồn có nhiều loại).
create table occupancy (
    id          uuid primary key,
    unit_id     uuid      not null,
    source_type text      not null check (source_type in ('CONTRACT')),
    source_id   uuid      not null,
    during      daterange not null check (not isempty(during) and not lower_inf(during)),
    created_at  timestamptz not null,
    created_by  text      not null,
    updated_at  timestamptz not null,
    updated_by  text      not null,
    constraint occupancy_source_uq unique (source_id),
    constraint occupancy_no_overlap exclude using gist (unit_id with =, during with &&)
);

-- Bản tính khoản phải thu (Q-06): mã cố định cho mỗi bộ (hợp đồng, loại, kỳ); mỗi lần tính lại tăng calc_no.
-- Lưu lịch đã dùng (bốn cột như contract) để tính lại sau này dùng lịch đã lưu (Q-08, Q-30).
create table receivable (
    id                uuid    primary key,
    contract_id       uuid    not null references contract (id),
    kind              text    not null check (kind in ('FIRST', 'PERIOD', 'SETTLEMENT')),
    period_id         uuid    references billing_period (id),
    calc_no           int     not null check (calc_no >= 1),
    issue_date        date    not null,
    due_date          date    not null,
    issue_immediately boolean not null,
    voided            boolean not null default false,
    schedule_kind     text    not null,
    due_day           int,
    rent_timing       text    not null,
    issue_day         int     not null check (issue_day between 1 and 28),
    total_vnd         bigint  not null,
    created_at        timestamptz not null,
    created_by        text    not null,
    updated_at        timestamptz not null,
    updated_by        text    not null,
    constraint receivable_contract_kind_period_uq unique nulls not distinct (contract_id, kind, period_id),
    constraint receivable_period_ck check ((kind = 'PERIOD') = (period_id is not null)),
    constraint receivable_schedule_ck check (
        rent_timing in ('PREPAID', 'POSTPAID')
        and ((schedule_kind = 'FIXED_DAY' and due_day between 0 and 28)
          or (schedule_kind = 'START_DAY' and due_day is null)))
);

create index receivable_contract_idx on receivable (contract_id);

-- Dòng của lần tính hiện hành (tính lại thay toàn bộ dòng). contract_id chép từ bản tính để ràng buộc
-- receivable_line_rent_no_overlap cấm hai dòng tiền thuê của cùng hợp đồng chồng ngày (Q-12): mỗi ngày thu một lần.
create table receivable_line (
    id             uuid   primary key,
    receivable_id  uuid   not null references receivable (id) on delete cascade,
    contract_id    uuid   not null,
    position       int    not null,
    type           text   not null check (type in ('RENT', 'DEPOSIT', 'DEPOSIT_TOPUP', 'ELECTRICITY', 'WATER',
                                                   'FIXED_FEE', 'PER_HEAD_FEE', 'ONE_OFF', 'DAMAGE', 'REFUND',
                                                   'PENALTY', 'ADJUSTMENT')),
    description    text   not null,
    quantity       bigint,
    unit_price_vnd bigint,
    amount_vnd     bigint not null,
    period_from    date,
    period_to      date,
    meter_id       uuid,
    reading_from   bigint,
    reading_to     bigint,
    created_at     timestamptz not null,
    created_by     text   not null,
    updated_at     timestamptz not null,
    updated_by     text   not null,
    constraint receivable_line_period_ck check (
        (period_from is null and period_to is null) or (period_from is not null and period_to >= period_from)),
    constraint receivable_line_rent_period_ck check (type <> 'RENT' or period_from is not null),
    constraint receivable_line_rent_no_overlap exclude using gist
        (contract_id with =, daterange(period_from, period_to, '[]') with &&) where (type = 'RENT')
);

create index receivable_line_receivable_idx on receivable_line (receivable_id);
