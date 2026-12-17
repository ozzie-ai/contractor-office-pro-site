-- ADR 0006: AI ballpark lines sync with price_source = 'ai_estimate'. The original check rejected them, which made
-- line_items pushes (and so the whole sync) fail for estimates containing a ballpark.
alter table public.line_items drop constraint if exists line_items_price_source_check;
alter table public.line_items add constraint line_items_price_source_check
  check (price_source in ('contractor', 'reference', 'ai_estimate', 'manual', 'none'));
