create table owner (
    id                   uuid primary key,
    name                 text    not null,
    kind                 text    not null check (kind in ('SELF', 'EXTERNAL')),
    phone                text,
    email                text,
    bank_name            text,
    bank_account_number  text,
    bank_account_holder  text,
    active               boolean not null default true,
    version              bigint  not null default 0,
    created_at           timestamptz not null,
    created_by           text        not null,
    updated_at           timestamptz not null,
    updated_by           text        not null
);

create index owner_name_idx on owner (name);
