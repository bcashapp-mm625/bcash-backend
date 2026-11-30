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

-- v1.2: multi-number devices, synced transactions, push notifications, in-app updates
create table if not exists devices (
  id        uuid primary key default gen_random_uuid(),
  user_id   uuid not null references users(id) on delete cascade,
  label     text not null default '',
  phone     text not null default '',
  platform  text not null default 'android',
  created_at timestamptz not null default now(),
  last_seen timestamptz not null default now(),
  unique (user_id, phone, label)
);
create index if not exists devices_user_idx on devices (user_id);

create table if not exists transactions (
  seq       bigserial primary key,
  user_id   uuid not null references users(id) on delete cascade,
  cid       text not null,
  phone     text not null default '',
  device_id uuid references devices(id) on delete set null,
  amount    numeric(14,2) not null,
  kind      text not null check (kind in ('IN','OUT')),
  party     text not null default '',
  sender    text not null default '',
  body      text not null default '',
  ts        timestamptz not null default now(),
  created_at timestamptz not null default now(),
  unique (user_id, cid)
);
create index if not exists tx_user_phone_ts_idx on transactions (user_id, phone, ts desc);
create index if not exists tx_user_seq_idx on transactions (user_id, seq);

create table if not exists notifications (
  id        bigserial primary key,
  user_id   uuid references users(id) on delete cascade,  -- null = everyone
  title     text not null,
  body      text not null default '',
  created_at timestamptz not null default now()
);
create index if not exists notif_user_idx on notifications (user_id, id);

create table if not exists app_versions (
  app          text primary key,          -- 'user' or 'admin'
  version_code integer not null,
  version_name text not null,
  apk_url      text not null,
  notes        text not null default '',
  updated_at   timestamptz not null default now()
);

-- v1.3: admin-controlled feature flags
alter table users add column if not exists subs_enabled boolean not null default true;
alter table users add column if not exists old_enabled boolean not null default true;

-- v1.4: per-wallet current balance (latest ts wins, no double add)
create table if not exists wallet_balances (
  device_id uuid not null references devices(id) on delete cascade,
  wallet text not null,
  amount numeric(18,2) not null,
  ts timestamptz not null,
  manual boolean not null default false,
  updated_at timestamptz not null default now(),
  primary key (device_id, wallet)
);

-- v1.4: profile fields + google sign-in
alter table users add column if not exists name text not null default '';
alter table users add column if not exists username text;
alter table users add column if not exists phone text not null default '';
alter table users add column if not exists google_sub text;
create unique index if not exists users_username_lower_idx on users (lower(username)) where username is not null;

-- v1.5: subscriptions (admin-managed prices; app is free unless enabled)
create table if not exists app_settings (key text primary key, value text not null);
create table if not exists plans (
  id serial primary key,
  days integer not null check (days > 0 and days <= 3650),
  price numeric(12,2) not null check (price >= 0),
  title text not null default '',
  created_at timestamptz not null default now()
);
alter table users add column if not exists sub_until timestamptz;

-- v1.6: support chat, banned identities, version history, plan features
create table if not exists support_messages (
  id bigserial primary key,
  user_id uuid not null references users(id) on delete cascade,
  from_admin boolean not null default false,
  body text not null,
  created_at timestamptz not null default now()
);
create index if not exists support_messages_user_idx on support_messages (user_id, id);
create table if not exists banned_identities (
  kind text not null, value text not null, created_at timestamptz not null default now(),
  primary key (kind, value)
);
create table if not exists app_version_history (
  id serial primary key, app text not null, version_code integer not null, version_name text not null default '',
  apk_url text not null, notes text not null default '', created_at timestamptz not null default now()
);
alter table plans add column if not exists feature text not null default 'all';
alter table users add column if not exists sub_features text not null default 'all';

alter table users add column if not exists hw text not null default '';

create table if not exists apk_files (app text not null, part int not null, data bytea not null, primary key (app, part));
create table if not exists apk_meta (app text primary key, size bigint not null, parts int not null, md5 text not null, updated_at timestamptz not null default now());

-- v1.21: admin roles, 2FA, audit log
alter table admins add column if not exists role text not null default 'super';
alter table admins add column if not exists totp_secret text;
alter table admins add column if not exists totp_on boolean not null default false;
create table if not exists admin_audit (
  id bigserial primary key,
  ts timestamptz not null default now(),
  admin_id uuid,
  admin_email text,
  role text,
  method text,
  path text,
  status int,
  ip text,
  meta text
);
create index if not exists admin_audit_ts_idx on admin_audit (ts desc);
create table if not exists admin_settings (k text primary key, v text not null);

alter table users add column if not exists sessions_valid_after timestamptz;
