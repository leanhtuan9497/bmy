-- Khách thuê. search_text: tên bỏ dấu, chữ thường, kèm số điện thoại (mã Java tính khi ghi).
create table tenant (
    id            uuid primary key,
    full_name     text   not null,
    phone         text,
    email         text,
    id_number     text,
    date_of_birth date,
    nationality   text,
    search_text   text   not null,
    version       bigint not null,
    created_at    timestamptz not null,
    created_by    text   not null,
    updated_at    timestamptz not null,
    updated_by    text   not null
);

create index tenant_search_idx on tenant (search_text text_pattern_ops);
