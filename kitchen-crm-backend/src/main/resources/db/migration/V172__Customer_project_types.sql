-- What the customer is having made: a kitchen, wardrobes, or both. Chosen when a customer is
-- added and shown as a tag wherever the customer appears (lists, quotation and design boards,
-- production). Stored as the names joined by a comma, "KITCHEN,WARDROBE", in that order.
--
-- Every customer on the books so far was a kitchen customer (the owner's call), so they all start
-- as KITCHEN; the few with wardrobes too get the second tag by hand on the customer form. The
-- column stays nullable: a customer the previous jar adds after a rollback has no value and shows
-- as "Not set" until somebody picks one.
ALTER TABLE customers ADD COLUMN project_types VARCHAR(64) NULL;
UPDATE customers SET project_types = 'KITCHEN' WHERE project_types IS NULL;
