CREATE TABLE bills_of_materials (
    product_id TEXT PRIMARY KEY CHECK (length(btrim(product_id)) > 0)
);

CREATE TABLE bill_of_materials_lines (
    product_id TEXT NOT NULL REFERENCES bills_of_materials (product_id) ON DELETE CASCADE,
    component_id TEXT NOT NULL CHECK (length(btrim(component_id)) > 0),
    quantity_per_product INTEGER NOT NULL CHECK (quantity_per_product > 0),
    PRIMARY KEY (product_id, component_id)
);
