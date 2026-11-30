-- Kết thúc hợp đồng khi cọc đã xử lý xong (kế hoạch 2d, việc 8; 8.5 bước 6, Q-35): ngày Tài chính báo cọc đã xử lý
-- xong (settledOn của finance.deposit.settled.v1). Có đúng khi hợp đồng ở ENDED.
alter table contract
    add column ended_on date,
    add constraint contract_ended_on_ck check ((status = 'ENDED') = (ended_on is not null));
