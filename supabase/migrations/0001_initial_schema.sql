-- Initial schema for FastFood Manager. Apply through Supabase SQL editor or CLI.
create extension if not exists pgcrypto;

create table if not exists public.organizations (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  currency text not null default 'XAF',
  created_at timestamptz not null default now()
);
create table if not exists public.establishments (
  id uuid primary key default gen_random_uuid(),
  organization_id uuid not null references public.organizations(id) on delete cascade,
  name text not null,
  timezone text not null default 'Africa/Douala',
  created_at timestamptz not null default now()
);
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  organization_id uuid references public.organizations(id) on delete set null,
  full_name text,
  role text not null default 'seller' check (role in ('admin','manager','seller')),
  created_at timestamptz not null default now()
);
create table if not exists public.products (
  id uuid primary key,
  organization_id uuid not null references public.organizations(id) on delete cascade,
  establishment_id uuid references public.establishments(id) on delete cascade,
  name text not null,
  category text not null default 'Autres',
  sale_price bigint not null check (sale_price > 0),
  unit_cost bigint not null default 0 check (unit_cost >= 0),
  stock integer not null default 0 check (stock >= 0),
  archived boolean not null default false,
  updated_at timestamptz not null default now()
);
create table if not exists public.sales (
  id uuid primary key,
  organization_id uuid not null references public.organizations(id) on delete cascade,
  establishment_id uuid references public.establishments(id) on delete set null,
  cashier_id uuid references auth.users(id),
  total bigint not null check (total >= 0),
  payment_method text not null default 'cash',
  status text not null default 'completed' check (status in ('completed','cancelled','refunded')),
  created_at timestamptz not null default now()
);
create table if not exists public.sale_lines (
  id uuid primary key default gen_random_uuid(),
  sale_id uuid not null references public.sales(id) on delete restrict,
  product_id uuid references public.products(id) on delete set null,
  product_name text not null,
  quantity integer not null check (quantity > 0),
  unit_price bigint not null check (unit_price >= 0),
  unit_cost bigint not null default 0 check (unit_cost >= 0)
);
create table if not exists public.expenses (
  id uuid primary key,
  organization_id uuid not null references public.organizations(id) on delete cascade,
  establishment_id uuid references public.establishments(id) on delete set null,
  label text not null,
  category text not null,
  amount bigint not null check (amount > 0),
  created_at timestamptz not null default now()
);
create table if not exists public.stock_movements (
  id uuid primary key,
  organization_id uuid not null references public.organizations(id) on delete cascade,
  establishment_id uuid references public.establishments(id) on delete set null,
  product_id uuid references public.products(id) on delete restrict,
  quantity_delta integer not null,
  reason text not null,
  created_at timestamptz not null default now()
);
create table if not exists public.audit_log (
  id uuid primary key default gen_random_uuid(),
  organization_id uuid not null references public.organizations(id) on delete cascade,
  actor_id uuid references auth.users(id),
  action text not null,
  entity_type text not null,
  entity_id uuid,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

alter table public.organizations enable row level security;
alter table public.establishments enable row level security;
alter table public.profiles enable row level security;
alter table public.products enable row level security;
alter table public.sales enable row level security;
alter table public.sale_lines enable row level security;
alter table public.expenses enable row level security;
alter table public.stock_movements enable row level security;
alter table public.audit_log enable row level security;

create or replace function public.current_org_id()
returns uuid language sql stable security definer set search_path = public
as $$ select organization_id from public.profiles where id = auth.uid() $$;

create policy "profiles_read_same_org" on public.profiles for select
using (id = auth.uid() or organization_id = public.current_org_id());
create policy "org_read_member" on public.organizations for select
using (id = public.current_org_id());
create policy "establishment_org_access" on public.establishments for all
using (organization_id = public.current_org_id())
with check (organization_id = public.current_org_id());
create policy "products_org_access" on public.products for all
using (organization_id = public.current_org_id())
with check (organization_id = public.current_org_id());
create policy "sales_org_access" on public.sales for all
using (organization_id = public.current_org_id())
with check (organization_id = public.current_org_id());
create policy "sale_lines_access" on public.sale_lines for all
using (exists(select 1 from public.sales s where s.id = sale_id and s.organization_id = public.current_org_id()))
with check (exists(select 1 from public.sales s where s.id = sale_id and s.organization_id = public.current_org_id()));
create policy "expenses_org_access" on public.expenses for all
using (organization_id = public.current_org_id())
with check (organization_id = public.current_org_id());
create policy "stock_org_access" on public.stock_movements for all
using (organization_id = public.current_org_id())
with check (organization_id = public.current_org_id());
create policy "audit_org_read" on public.audit_log for select
using (organization_id = public.current_org_id());
