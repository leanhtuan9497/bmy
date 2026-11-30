-- Trạng thái hóa đơn của bản tính, do Tài chính báo qua sự kiện finance.invoice.upserted.v1 (kế hoạch 2c, việc 9; Q-35, Q-37).
-- issued_calc_no là calc_no của lần tính mà hóa đơn nói tới; chỉ ghi khi số mới >= số đang lưu, nên sự kiện cũ đến
-- muộn không đè bản mới. Bản tính "đã phát hành" khi invoice_status = 'ISSUED' và issued_calc_no = calc_no.
-- Cả hai null: chưa có hóa đơn nào báo về.
alter table receivable
    add column issued_calc_no int,
    add column invoice_status text,
    add constraint receivable_invoice_status_ck check (invoice_status in ('DRAFT', 'ISSUED', 'VOIDED')),
    add constraint receivable_issued_calc_no_ck check (issued_calc_no is null or issued_calc_no >= 1),
    add constraint receivable_invoice_pair_ck check ((invoice_status is null) = (issued_calc_no is null));
