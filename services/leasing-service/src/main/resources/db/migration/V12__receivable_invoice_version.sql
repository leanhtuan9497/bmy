-- Phán quyết R4 (kế hoạch 2c, việc 9, sửa vòng 1): hai sự kiện hóa đơn cùng calcNo (DRAFT, ISSUED, VOIDED) được xếp
-- theo aggregateVersion của hóa đơn (Q-37), không theo thứ tự giao tin. invoice_version là aggregateVersion của sự kiện
-- đã ghi gần nhất; (issued_calc_no, invoice_version) so sánh theo thứ tự từ điển.
-- Dòng đã có trạng thái từ V11 (chưa có dữ liệu thật) nhận phiên bản 0.
alter table receivable
    add column invoice_version bigint;

update receivable set invoice_version = 0 where invoice_status is not null;

alter table receivable
    drop constraint receivable_invoice_pair_ck,
    add constraint receivable_invoice_version_ck check (invoice_version is null or invoice_version >= 0),
    add constraint receivable_invoice_triple_ck check (
        (invoice_status is null) = (issued_calc_no is null) and (invoice_status is null) = (invoice_version is null));
