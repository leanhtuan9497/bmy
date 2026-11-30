-- Báo trả phòng (kế hoạch 2d, việc 1; 8.5 bước 1, Q-24): ngày khách báo, lưu để đối chiếu, không ràng buộc số ngày
-- báo trước. move_out_date (V5) là ngày ra. Cả hai có khi hợp đồng ở NOTICE_GIVEN trở đi; hủy báo trả xóa cả hai (Q-27).
alter table contract
    add column notice_given_on date,
    add constraint contract_notice_ck check ((move_out_date is null) = (notice_given_on is null)),
    add constraint contract_move_out_ck check (move_out_date is null or move_out_date >= start_date);
