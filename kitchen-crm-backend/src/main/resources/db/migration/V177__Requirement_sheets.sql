-- Several requirement sheets per customer: more than one kitchen (main kitchen, work kitchen…) and
-- wardrobes (master bedroom, kids' room…), each its own checklist.
--
-- Only a new table, for the sheets' names and order. The checklist answers stay in
-- customer_requirement_items: the first kitchen sheet keeps its rows exactly as before; the rows of
-- every other sheet carry its id in front of the item key ("s12:units.sink"). The jar before this one
-- does not know such keys and leaves them alone, so it still shows and saves the first kitchen sheet.

CREATE TABLE customer_requirement_sheets (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    customer_id BIGINT      NOT NULL,
    kind        VARCHAR(16) NOT NULL,          -- KITCHEN | WARDROBE
    name        VARCHAR(80) NOT NULL,
    position    INT         NOT NULL DEFAULT 0,
    legacy      TINYINT(1)  NOT NULL DEFAULT 0, -- 1 = the first kitchen sheet (its rows have no prefix); only its name is kept here
    created_at  DATETIME    NOT NULL,
    updated_at  DATETIME    NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_requirement_sheets_customer (customer_id),
    CONSTRAINT fk_requirement_sheets_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
