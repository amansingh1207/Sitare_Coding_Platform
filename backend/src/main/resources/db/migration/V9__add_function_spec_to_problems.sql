-- Optional JSON description of a problem's function signature and input layout.
-- NULL means the bundled function-specs.json is consulted by slug instead.
ALTER TABLE problems ADD COLUMN function_spec TEXT;
