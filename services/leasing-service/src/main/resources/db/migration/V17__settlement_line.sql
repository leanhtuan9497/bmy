-- Dòng nhập tay của quyết toán trả phòng (kế hoạch 2d, việc 6; 8.5 bước 3–4, Q-24, Q-29; phán quyết R5).
-- Một hợp đồng nhiều dòng, theo position (thứ tự nhập). Dấu theo loại: DAMAGE, PENALTY dương; REFUND âm; ADJUSTMENT
-- khác 0. Lý do bắt buộc trừ DAMAGE (bồi thường đã có biên bản). handover_item_id: hạng mục hư hỏng của biên bản, tùy
-- chọn; hạng mục bị thay khi biên bản còn nháp thì dòng mất liên kết, không mất dòng. Dịch vụ kiểm trước (400
-- SETTLEMENT_LINE_INVALID); các ràng buộc dưới đây lặp lại quy tắc làm chỗ dựa cuối.
create table settlement_line (
    id               uuid        primary key,
    contract_id      uuid        not null references contract (id),
    position         int         not null,
    type             text        not null,
    description      text        not null,
    amount_vnd       bigint      not null,
    reason           text,
    handover_item_id uuid        references handover_item (id) on delete set null,
    version          bigint      not null,
    created_at       timestamptz not null,
    created_by       text        not null,
    updated_at       timestamptz not null,
    updated_by       text        not null,
    constraint settlement_line_type_ck check (type in ('DAMAGE', 'REFUND', 'PENALTY', 'ADJUSTMENT')),
    constraint settlement_line_sign_ck check (case type
        when 'DAMAGE' then amount_vnd > 0
        when 'PENALTY' then amount_vnd > 0
        when 'REFUND' then amount_vnd < 0
        else amount_vnd <> 0 end),
    constraint settlement_line_reason_ck check (type = 'DAMAGE' or (reason is not null and btrim(reason) <> '')),
    constraint settlement_line_description_ck check (btrim(description) <> ''),
    constraint settlement_line_position_uq unique (contract_id, position)
);

create index settlement_line_handover_item_idx on settlement_line (handover_item_id) where handover_item_id is not null;
