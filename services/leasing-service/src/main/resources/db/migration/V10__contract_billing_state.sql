-- Chốt kỳ (kế hoạch 2c, việc 8; Q-12). Con trỏ phí tháng của mỗi hợp đồng: "phí cố định và phí theo đầu người đã tính
-- đến hết tháng" (dạng 2026-11). T (tiền thuê đã tính đến) không lưu: suy từ dòng RENT (max period_to). Điện nước và
-- khoản phát sinh "đã lên hóa đơn" suy từ kỳ của bản tính PERIOD mới nhất của hợp đồng.
-- Bảng vệ tinh 1–1 của hợp đồng nên xóa theo hợp đồng (hợp đồng thật không bị xóa; chỉ test dọn bảng).
create table contract_billing_state (
    contract_id          uuid not null,
    fees_charged_through text not null,
    created_at           timestamptz not null,
    created_by           text not null,
    updated_at           timestamptz not null,
    updated_by           text not null,
    constraint contract_billing_state_pkey primary key (contract_id),
    constraint contract_billing_state_contract_fk foreign key (contract_id) references contract (id) on delete cascade,
    constraint contract_billing_state_month_ck check (fees_charged_through ~ '^[0-9]{4}-(0[1-9]|1[0-2])$')
);

-- Phán quyết R1: bản tính kỳ giữ hai con trỏ nó đã bắt đầu từ đó (T và con trỏ phí đưa vào bộ tính), để tính lại
-- (việc 10) chạy lại đúng phép tính mà không phải suy ngược. Chỉ bản tính PERIOD có; null nghĩa là "chưa tính gì".
alter table receivable
    add column rent_through_before date,
    add column fees_through_before text,
    add constraint receivable_fees_through_before_ck
        check (fees_through_before is null or fees_through_before ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    add constraint receivable_pointers_period_ck
        check (kind = 'PERIOD' or (rent_through_before is null and fees_through_before is null));
