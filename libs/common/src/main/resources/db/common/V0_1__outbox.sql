-- Bảng chờ gửi (transactional outbox): sự kiện ghi cùng giao dịch với dữ liệu nghiệp vụ,
-- tiến trình đẩy đọc theo thứ tự seq và gửi lên RabbitMQ.
create table outbox_event (
    id          uuid        primary key,
    seq         bigint      generated always as identity,
    routing_key text        not null,
    payload     jsonb       not null,
    occurred_at timestamptz not null,
    sent_at     timestamptz null
);

-- Tiến trình đẩy chỉ đọc dòng chưa gửi, theo seq.
create index outbox_event_pending_idx on outbox_event (seq) where sent_at is null;

-- Việc dọn hằng ngày xóa dòng đã gửi theo sent_at.
create index outbox_event_sent_at_idx on outbox_event (sent_at) where sent_at is not null;
