/*
 * Copyright (c) UChicago Argonne, LLC. All rights reserved.
 * See LICENSE file.
 */
package gov.anl.aps.cdb.portal.controllers;

import gov.anl.aps.cdb.portal.constants.EntityTypeName;
import gov.anl.aps.cdb.portal.controllers.settings.ItemDomainMachineDesignSettings;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignRelationshipControllerUtility;
import gov.anl.aps.cdb.portal.model.db.entities.ItemDomainMachineDesign;
import gov.anl.aps.cdb.portal.utilities.SessionUtility;
import java.util.List;
import jakarta.enterprise.context.SessionScoped;
import jakarta.faces.model.DataModel;
import jakarta.faces.model.ListDataModel;
import jakarta.inject.Named;

/**
 * Generic machine relationship hierarchies (e.g. Beam Path); each top-level
 * node defines what its tree represents.
 */
@Named(ItemDomainMachineDesignRelationshipController.controllerNamed)
@SessionScoped
public class ItemDomainMachineDesignRelationshipController extends ItemDomainMachineDesignRelationshipBaseController<ItemDomainMachineDesignRelationshipControllerUtility> {

    public final static String controllerNamed = "itemDomainMachineDesignRelationshipController";

    @Override
    protected String getViewPath() {
        return "/views/itemDomainMachineDesignRelationship/view.xhtml";
    }

    @Override
    public String getItemListPageTitle() {
        return "Machine: Relationship Hierarchies";
    }

    @Override
    public String getDisplayEntityTypeName() {
        return "Relationship Machine Element";
    }

    @Override
    public DataModel getTopLevelMachineDesignSelectionList() {
        ItemDomainMachineDesign current = getCurrent();
        if (current == null) {
            return null;
        }

        DataModel topLevelMachineDesignSelectionList = current.getTopLevelMachineDesignSelectionList();

        if (topLevelMachineDesignSelectionList == null) {
            List<ItemDomainMachineDesign> topLevelItems = itemDomainMachineDesignFacade.getTopLevelMachineDesignRelationship();

            removeTopLevelParentOfItemFromList(current, topLevelItems);

            topLevelMachineDesignSelectionList = new ListDataModel(topLevelItems);
            current.setTopLevelMachineDesignSelectionList(topLevelMachineDesignSelectionList);
        }

        return topLevelMachineDesignSelectionList;
    }

    public static ItemDomainMachineDesignRelationshipController getInstance() {
        return (ItemDomainMachineDesignRelationshipController) SessionUtility.findBean(controllerNamed);
    }

    @Override
    public List<ItemDomainMachineDesign> getDefaultTopLevelMachineList() {
        return itemDomainMachineDesignFacade.getTopLevelMachineDesignRelationship();
    }

    @Override
    protected ItemDomainMachineDesignRelationshipControllerUtility createControllerUtilityInstance() {
        return new ItemDomainMachineDesignRelationshipControllerUtility();
    }

    @Override
    protected ItemDomainMachineDesignSettings createNewSettingObject() {
        return new ItemDomainMachineDesignSettings(this);
    }

    @Override
    protected EntityTypeName getRelationshipMachineEntityType() {
        return EntityTypeName.relationship;
    }

    @Override
    public boolean getEntityDisplayDeletedItems() {
        return true;
    }

    @Override
    public String deletedItemsList() {
        String deletedItemsList = super.deletedItemsList();
        return "/views/itemDomainMachineDesign/" + deletedItemsList;
    }

}
