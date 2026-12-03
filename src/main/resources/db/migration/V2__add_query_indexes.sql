-- Indexes added after the first round of query work:
--   * product search filters on lower(name) and lower(sku)
--   * the history endpoint reads one product's movements newest-first
--   * the low-stock report only looks at active products

CREATE INDEX idx_product_lower_name ON product (lower(name));
CREATE INDEX idx_product_lower_sku ON product (lower(sku));
CREATE INDEX idx_product_active ON product (sku) WHERE active;

CREATE INDEX idx_stock_movement_product_created
    ON stock_movement (product_id, created_at DESC, id DESC);

CREATE INDEX idx_stock_level_quantity ON stock_level (quantity);
