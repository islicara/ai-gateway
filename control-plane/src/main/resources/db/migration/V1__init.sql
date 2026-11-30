create table plan (
    id                  bigserial primary key,
    name                varchar(50) not null unique,
    requests_per_minute integer not null check (requests_per_minute > 0),
    burst               integer not null check (burst > 0)
);

create table client (
    id         uuid primary key,
    name       varchar(120) not null,
    plan_id    bigint not null references plan (id),
    status     varchar(20) not null default 'ACTIVE',
    created_at timestamptz not null default now()
);

create table api_key (
    id         uuid primary key,
    client_id  uuid not null references client (id),
    key_prefix varchar(12) not null,
    key_hash   varchar(64) not null unique,
    revoked_at timestamptz,
    created_at timestamptz not null default now()
);

create index idx_api_key_client on api_key (client_id);

insert into plan (name, requests_per_minute, burst) values
    ('free', 60, 20),
    ('pro', 600, 200);
