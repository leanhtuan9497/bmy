-- Tính lại (kế hoạch 2c, việc 10; Q-30). needs_recalc: dữ liệu bản tính phụ thuộc đã đổi mà chưa ai tính lại nó (sửa
-- chỉ số kỳ N đánh dấu bản tính kỳ sau; bản tính đã phát hành mà dữ liệu đổi). Tính lại thì cờ tắt.
-- last_reason: lý do của lần tính lại gần nhất (bắt buộc khi tính lại bản đã phát hành), đi vào trường reason của
-- ReceivableCalculated; null ở lần tính đầu và khi tự tính lại.
alter table receivable
    add column needs_recalc boolean not null default false,
    add column last_reason text,
    add constraint receivable_last_reason_ck check (last_reason is null or btrim(last_reason) <> '');
