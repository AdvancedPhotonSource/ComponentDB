--
-- Copyright (c) UChicago Argonne, LLC. All rights reserved.
-- See LICENSE file.
--

-- Updates for the next release; rename to updateTo<VERSION>.sql (or merge into it) when released.
-- Execute by running `mysql CDB_DB_NAME -h 127.0.0.1 -u cdb -p < updateToNext.sql`

-- Generic machine relationship hierarchies (e.g. Beam Path); top-level nodes are marked with the 'Relationship' entity type.
INSERT IGNORE INTO `relationship_type` VALUES
(7,'Generic Machine Relationship','Generic machine hierarchy; the top-level node defines its purpose (e.g. Beam Path)',NULL);

INSERT IGNORE INTO `entity_type` VALUES
(12,'Relationship','Entity type used for marking top-level nodes of generic machine relationship hierarchies.');

-- Tree-scoped (link_item_element_id) relationship procedures for generic machine relationships.
delimiter //

-- Generic machine relationship variants: link_element_id (link_item_element_id) identifies the tree a relationship belongs to.
DROP PROCEDURE IF EXISTS fetch_relationship_children_items_by_link;//
CREATE PROCEDURE `fetch_relationship_children_items_by_link` (IN item_id INT, IN relationship_type_id INT, IN parent_relationship_id INT, IN link_element_id INT) 
BEGIN
	SELECT item.*, ier.id as parent_relationship_id
	FROM item_element_relationship ier
	INNER JOIN v_item_self_element vitem1 on ier.first_item_element_id = vitem1.self_element_id
	INNER JOIN v_item_self_element vitem2 on ier.second_item_element_id = vitem2.self_element_id
	INNER JOIN item on vitem1.item_id = item.id	
	WHERE ier.relationship_type_id = relationship_type_id and vitem2.item_id = item_id
	AND ier.link_item_element_id = link_element_id
	AND (parent_relationship_id IS NULL OR ier.relationship_id_for_parent = parent_relationship_id or ier.relationship_id_for_parent is null)
	-- first_sort_order is the child's position under its parent; unsorted children last.
	ORDER BY ier.first_sort_order IS NULL, ier.first_sort_order, item.name;
END //

DROP PROCEDURE IF EXISTS fetch_relationship_parent_items_by_link;//
CREATE PROCEDURE `fetch_relationship_parent_items_by_link` (IN item_id int, IN relationship_type_id int, IN parent_relationship_id int, IN link_element_id INT) 
BEGIN   	
	SELECT item.*, ier.relationship_id_for_parent as parent_relationship_id
	FROM item_element_relationship ier
	INNER JOIN v_item_self_element vitem1 on ier.first_item_element_id = vitem1.self_element_id
	INNER JOIN v_item_self_element vitem2 on ier.second_item_element_id = vitem2.self_element_id
	INNER JOIN item on vitem2.item_id = item.id	
	WHERE ier.relationship_type_id = relationship_type_id 
	AND vitem1.item_id = item_id
	AND ier.link_item_element_id = link_element_id
	AND (parent_relationship_id IS NULL OR ier.id = parent_relationship_id); 
END //

DROP PROCEDURE IF EXISTS is_item_relationship_have_circular_reference_by_link;//
CREATE PROCEDURE `is_item_relationship_have_circular_reference_by_link` (IN relationship_type_id int, IN parent_item_id int, IN proposed_child_item_id int, IN link_element_id int)
BEGIN	
	-- Same as is_item_relationship_have_circular_reference but limited to a single tree.
	SELECT * FROM item WHERE ID IN (
		WITH RECURSIVE parent_relationship_hierarchy AS (
			SELECT vrh.* 
			FROM v_relationship_hierarchy vrh
			INNER JOIN item_element_relationship ier ON ier.id = vrh.item_element_relationship_id
			WHERE vrh.child_item_id = parent_item_id
			AND vrh.relationship_type_id = relationship_type_id
			AND ier.link_item_element_id = link_element_id
			UNION
			SELECT vrh2.*
			FROM v_relationship_hierarchy vrh2
			INNER JOIN item_element_relationship ier2 ON ier2.id = vrh2.item_element_relationship_id
			INNER JOIN parent_relationship_hierarchy a ON vrh2.child_item_id = a.parent_item_id
			WHERE vrh2.relationship_type_id = relationship_type_id
			AND ier2.link_item_element_id = link_element_id
		)		
		SELECT prh.parent_item_id
		FROM parent_relationship_hierarchy prh
	) and ID IN (
	SELECT id FROM item WHERE 
	ID = proposed_child_item_id 
	OR ID IN (
		WITH RECURSIVE child_relationship_hierarchy AS (
			SELECT vrh.* 
			FROM v_relationship_hierarchy vrh
			INNER JOIN item_element_relationship ier ON ier.id = vrh.item_element_relationship_id
			WHERE vrh.parent_item_id = proposed_child_item_id
			AND vrh.relationship_type_id = relationship_type_id
			AND ier.link_item_element_id = link_element_id
			UNION
			SELECT vrh2.*
			FROM v_relationship_hierarchy vrh2
			INNER JOIN item_element_relationship ier2 ON ier2.id = vrh2.item_element_relationship_id
			INNER JOIN child_relationship_hierarchy a ON vrh2.parent_item_id = a.child_item_id
			WHERE vrh2.relationship_type_id = relationship_type_id
			AND ier2.link_item_element_id = link_element_id
		)		
		SELECT crh.child_item_id
		FROM child_relationship_hierarchy crh)
	);
END //

delimiter ;
