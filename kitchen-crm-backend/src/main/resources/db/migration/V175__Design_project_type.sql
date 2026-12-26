-- A customer can have a Kitchen design and a Wardrobe design, each its own job (with its own
-- designer, versions and approval). design_phase gets the project type it is for.
--
-- Additive only: the jar before this one ignores the column and still starts. A design it creates
-- during a rollback has no type; the screens and the service then take the customer's first
-- project type for it (DesignJobServiceImpl.typeOf).
--
-- Every design so far was made for the customer as a whole: it becomes the Kitchen design, or the
-- Wardrobe design for a wardrobe-only customer. The administrator can change it on the Designs page.

ALTER TABLE design_phase ADD COLUMN project_type VARCHAR(16) NULL;

UPDATE design_phase d
JOIN customers c ON c.id = d.customer_id
SET d.project_type = CASE
        WHEN c.project_types IS NULL OR c.project_types = '' OR FIND_IN_SET('KITCHEN', c.project_types) > 0
            THEN 'KITCHEN'
        ELSE 'WARDROBE'
    END;

UPDATE design_phase SET project_type = 'KITCHEN' WHERE project_type IS NULL;

CREATE INDEX idx_design_phase_customer_type ON design_phase (customer_id, project_type);
