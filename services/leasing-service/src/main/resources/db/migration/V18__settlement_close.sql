-- Chốt quyết toán (kế hoạch 2d, việc 7; 8.5 bước 4, Q-29, Q-30, Q-36).
--
-- 1. Bản tính SETTLEMENT giữ các con trỏ mà phép tính lúc chốt bắt đầu từ đó, như bản tính PERIOD (V10, phán quyết R1),
--    để tính lại quyết toán chạy lại đúng phép tính: sau khi chốt, T của hợp đồng đã gồm dòng tiền thuê của chính quyết
--    toán và con trỏ phí đã sang tháng chứa ngày ra. periods_billed_through_before là kỳ của bản tính PERIOD mới nhất
--    lúc chốt (điện nước của các kỳ đã chốt sau kỳ đó lên quyết toán); null nghĩa là chưa có kỳ nào lên hóa đơn.
alter table receivable
    add column periods_billed_through_before text,
    drop constraint receivable_pointers_period_ck,
    add constraint receivable_pointers_kind_ck check (kind in ('PERIOD', 'SETTLEMENT')
        or (rent_through_before is null and fees_through_before is null)),
    add constraint receivable_periods_billed_kind_ck check (kind = 'SETTLEMENT'
        or periods_billed_through_before is null),
    add constraint receivable_periods_billed_ck check (periods_billed_through_before is null
        or periods_billed_through_before ~ '^[0-9]{4}-(0[1-9]|1[0-2])$');

-- 2. Khoản phát sinh mà quyết toán đã thu (khoản của kỳ đang mở hoặc kỳ đã chốt mà chưa lên hóa đơn kỳ nào): ghi mã bản
--    tính quyết toán lên khoản lúc chốt. Khoản đã ghi không sửa, không xóa được nữa (409 SETTLEMENT_CLOSED); tính lại
--    quyết toán lấy đúng các khoản này, nên mỗi khoản lên đúng một bản tính.
alter table one_off_charge
    add column settlement_receivable_id uuid,
    add constraint one_off_charge_settlement_fk foreign key (settlement_receivable_id) references receivable (id);

create index one_off_charge_settlement_idx on one_off_charge (settlement_receivable_id)
    where settlement_receivable_id is not null;
