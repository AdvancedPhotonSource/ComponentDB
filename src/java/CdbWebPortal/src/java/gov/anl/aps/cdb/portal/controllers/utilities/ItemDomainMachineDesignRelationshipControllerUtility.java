/*
 * Copyright (c) UChicago Argonne, LLC. All rights reserved.
 * See LICENSE file.
 */
package gov.anl.aps.cdb.portal.controllers.utilities;

import gov.anl.aps.cdb.common.exceptions.CdbException;
import gov.anl.aps.cdb.portal.constants.EntityTypeName;
import gov.anl.aps.cdb.portal.constants.ItemElementRelationshipTypeNames;
import gov.anl.aps.cdb.portal.model.db.entities.EntityType;
import gov.anl.aps.cdb.portal.model.db.entities.ItemDomainMachineDesign;
import gov.anl.aps.cdb.portal.model.db.entities.UserInfo;
import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Generic machine relationship hierarchies (e.g. Beam Path). The top-level node
 * defines the purpose of each tree; relationships are tagged with that node.
 */
public class ItemDomainMachineDesignRelationshipControllerUtility extends ItemDomainMachineDesignRelationshipBaseControllerUtility {

    private static final Logger logger = LogManager.getLogger(ItemDomainMachineDesignRelationshipControllerUtility.class.getName());

    @Override
    public List<ItemDomainMachineDesign> getItemList() {
        return itemFacade.getTopLevelMachineDesignRelationship();
    }

    public void assignRelationshipAttributes(ItemDomainMachineDesign newItem) {
        String entityTypeName = EntityTypeName.relationship.getValue();
        EntityType entityType = entityTypeFacade.findByName(entityTypeName);
        if (newItem.getEntityTypeList() == null) {
            try {
                newItem.setEntityTypeList(new ArrayList());
            } catch (CdbException ex) {
                logger.error(ex);
            }
        }
        newItem.getEntityTypeList().add(entityType);
    }

    @Override
    public ItemDomainMachineDesign createEntityInstance(UserInfo sessionUser) {
        ItemDomainMachineDesign newItem = super.createEntityInstance(sessionUser);

        assignRelationshipAttributes(newItem);

        return newItem;
    }

    @Override
    public ItemElementRelationshipTypeNames getRelationshipTypeName() {
        return ItemElementRelationshipTypeNames.genericMachine;
    }

    @Override
    public EntityTypeName getRelationshipMachineEntityTypeName() {
        return EntityTypeName.relationship;
    }

    @Override
    protected boolean isAllowMultipleRelationships() {
        return true;
    }

    @Override
    public boolean isScopedByTree() {
        return true;
    }

}
