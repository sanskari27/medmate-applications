-- Medicine catalog. Own Flyway history, starting at V1. Not the pharmacy database.
-- pg_trgm is created here so a new database can build the search indexes.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE catalog_product (
  product_id text PRIMARY KEY
);

CREATE TABLE drugs (
  product_id text PRIMARY KEY REFERENCES catalog_product (product_id),
  product_name text NOT NULL,
  display_name text,
  marketer_name text,
  marketer_address text,
  medicine_type text,
  introduction text,
  benefits text,
  how_to_use text,
  if_miss text,
  packaging_detail text,
  package text,
  qty_amount numeric,
  qty_unit text,
  qty_raw text,
  product_form text,
  mrp numeric(12, 2),
  prescription_required boolean NOT NULL,
  storage text,
  how_it_works text,
  country_of_origin text,
  source_file text,
  created_by uuid NOT NULL,
  created_at timestamptz NOT NULL,
  updated_by uuid NOT NULL,
  updated_at timestamptz NOT NULL
);

CREATE TABLE drug_ingredients (
  product_id text NOT NULL REFERENCES drugs (product_id),
  position integer NOT NULL,
  name text NOT NULL,
  strength text,
  amount numeric,
  unit text,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE drug_safety (
  product_id text NOT NULL REFERENCES drugs (product_id),
  position integer NOT NULL,
  topic text NOT NULL,
  level text,
  detail text,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE drug_facts (
  product_id text NOT NULL REFERENCES drugs (product_id),
  position integer NOT NULL,
  label text NOT NULL,
  value text,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE drug_uses (
  product_id text NOT NULL REFERENCES drugs (product_id),
  position integer NOT NULL,
  use_text text NOT NULL,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE drug_side_effects (
  product_id text NOT NULL REFERENCES drugs (product_id),
  position integer NOT NULL,
  effect text NOT NULL,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE drug_questions (
  product_id text NOT NULL REFERENCES drugs (product_id),
  position integer NOT NULL,
  question text NOT NULL,
  answer text,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE drug_interactions (
  product_id text NOT NULL REFERENCES drugs (product_id),
  position integer NOT NULL,
  drug text,
  route text,
  severity text,
  other_product text,
  interacts_with text,
  detail text,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE drug_images (
  product_id text NOT NULL REFERENCES drugs (product_id),
  position integer NOT NULL,
  url text NOT NULL,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE drug_categories (
  product_id text NOT NULL REFERENCES drugs (product_id),
  position integer NOT NULL,
  segment text NOT NULL,
  PRIMARY KEY (product_id, position)
);

CREATE INDEX drugs_product_name_id ON drugs (product_name, product_id);
CREATE INDEX drugs_product_name_trgm ON drugs USING gin (product_name gin_trgm_ops);
CREATE INDEX drugs_display_name_trgm ON drugs USING gin (display_name gin_trgm_ops);
CREATE INDEX drugs_marketer_name_trgm ON drugs USING gin (marketer_name gin_trgm_ops);
CREATE INDEX drugs_medicine_type_trgm ON drugs USING gin (medicine_type gin_trgm_ops);
CREATE INDEX drugs_product_form_trgm ON drugs USING gin (product_form gin_trgm_ops);

CREATE TABLE otc_fmcg (
  product_id text PRIMARY KEY REFERENCES catalog_product (product_id),
  product_name text,
  display_name text,
  marketing_company text,
  type text,
  packaging text,
  package text,
  qty_amount numeric,
  qty_unit text,
  qty_raw text,
  product_form text,
  mrp numeric(12, 2),
  information text,
  directions_for_use text,
  country_of_origin text,
  marketer_name text,
  marketer_address text,
  source_file text,
  created_by uuid NOT NULL,
  created_at timestamptz NOT NULL,
  updated_by uuid NOT NULL,
  updated_at timestamptz NOT NULL
);

CREATE TABLE otc_fmcg_categories (
  product_id text NOT NULL REFERENCES otc_fmcg (product_id),
  position integer NOT NULL,
  segment text NOT NULL,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE otc_fmcg_highlights (
  product_id text NOT NULL REFERENCES otc_fmcg (product_id),
  position integer NOT NULL,
  highlight text NOT NULL,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE otc_fmcg_ingredients (
  product_id text NOT NULL REFERENCES otc_fmcg (product_id),
  position integer NOT NULL,
  ingredient text NOT NULL,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE otc_fmcg_benefits (
  product_id text NOT NULL REFERENCES otc_fmcg (product_id),
  position integer NOT NULL,
  benefit text NOT NULL,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE otc_fmcg_safety (
  product_id text NOT NULL REFERENCES otc_fmcg (product_id),
  position integer NOT NULL,
  safety_text text NOT NULL,
  PRIMARY KEY (product_id, position)
);

CREATE TABLE otc_fmcg_images (
  product_id text NOT NULL REFERENCES otc_fmcg (product_id),
  position integer NOT NULL,
  url text NOT NULL,
  PRIMARY KEY (product_id, position)
);

CREATE INDEX otc_fmcg_product_name_id ON otc_fmcg (product_name, product_id);
CREATE INDEX otc_fmcg_product_name_trgm ON otc_fmcg USING gin (product_name gin_trgm_ops);
CREATE INDEX otc_fmcg_display_name_trgm ON otc_fmcg USING gin (display_name gin_trgm_ops);
CREATE INDEX otc_fmcg_marketer_name_trgm ON otc_fmcg USING gin (marketer_name gin_trgm_ops);
CREATE INDEX otc_fmcg_marketing_company_trgm ON otc_fmcg USING gin (marketing_company gin_trgm_ops);
CREATE INDEX otc_fmcg_type_trgm ON otc_fmcg USING gin (type gin_trgm_ops);
CREATE INDEX otc_fmcg_product_form_trgm ON otc_fmcg USING gin (product_form gin_trgm_ops);
