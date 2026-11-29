-- B Cash schema (PostgreSQL 13+)
create extension if not exists pgcrypto;

create table if not exists users (
  id          uuid primary key default gen_random_uuid(),
  email       text not null unique,
  pass_hash   text not null,
  income      numeric(14,2) not null default 0,
  expense     numeric(14,2) not null default 0,
  tx_count    integer not null default 0,
  blocked     boolean not null default false,
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now()
);

-- email is always stored lowercase
create unique index if not exists users_email_lower_idx on users (lower(email));
create index if not exists users_created_idx on users (created_at desc);
create index if not exists users_blocked_idx on users (blocked) where blocked;

create table if not exists admins (
  user_id  uuid primary key references users(id) on delete cascade,
  added_at timestamptz not null default now()
);

-- optional: per-day aggregates, keeps the dashboard fast at large user counts
create table if not exists daily_stats (
  user_id uuid not null references users(id) on delete cascade,
  day     date not null,
  income  numeric(14,2) not null default 0,
  expense numeric(14,2) not null default 0,
  primary key (user_id, day)
);
