-- Dấu "đã xử lý" của bên nhận (inbox): mỗi cặp (sự kiện, bên nhận) chỉ được xử lý một lần.
-- IdempotentConsumer chèn dấu cùng giao dịch với việc xử lý; InboxCleanup xóa dấu quá 30 ngày.
create table processed_event (
    event_id     uuid        not null,
    consumer     text        not null,
    processed_at timestamptz not null default now(),
    primary key (event_id, consumer)
);

-- Việc dọn hằng ngày xóa theo processed_at.
create index processed_event_processed_at_idx on processed_event (processed_at);
