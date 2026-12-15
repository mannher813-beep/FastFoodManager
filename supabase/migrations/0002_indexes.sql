-- Index de performance (à exécuter après 0001).
create index if not exists idx_establishments_org on public.establishments(organization_id);
create index if not exists idx_profiles_org on public.profiles(organization_id);
create index if not exists idx_products_org on public.products(organization_id);
create index if not exists idx_sales_org_created on public.sales(organization_id, created_at desc);
create index if not exists idx_sale_lines_sale on public.sale_lines(sale_id);
create index if not exists idx_expenses_org_created on public.expenses(organization_id, created_at desc);
create index if not exists idx_stock_mov_org_created on public.stock_movements(organization_id, created_at desc);
create index if not exists idx_audit_org_created on public.audit_log(organization_id, created_at desc);
