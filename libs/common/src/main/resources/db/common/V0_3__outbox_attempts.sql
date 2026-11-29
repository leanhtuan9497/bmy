-- Đếm số lần gửi thất bại của từng dòng chờ gửi và lưu lý do lần thất bại gần nhất,
-- để một dòng luôn lỗi (chặn mọi dòng sau nó) lộ ra qua số đo bmy.outbox.max.attempts và log.
alter table outbox_event
    add column attempts   int  not null default 0,
    add column last_error text null;
