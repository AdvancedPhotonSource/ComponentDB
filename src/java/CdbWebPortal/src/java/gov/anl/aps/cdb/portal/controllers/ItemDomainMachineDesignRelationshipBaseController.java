/*
 * Copyright (c) UChicago Argonne, LLC. All rights reserved.
 * See LICENSE file.
 */
package gov.anl.aps.cdb.portal.controllers;

import gov.anl.aps.cdb.common.exceptions.CdbException;
import gov.anl.aps.cdb.common.exceptions.InvalidArgument;
import gov.anl.aps.cdb.common.exceptions.InvalidObjectState;
import gov.anl.aps.cdb.portal.constants.EntityTypeName;
import gov.anl.aps.cdb.portal.constants.ItemElementRelationshipTypeNames;
import gov.anl.aps.cdb.portal.controllers.settings.ItemDomainMachineDesignSettings;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignRelationshipBaseControllerUtility;
import gov.anl.aps.cdb.portal.model.ItemDomainMachineDesignBaseTreeNode;
import gov.anl.aps.cdb.portal.model.ItemDomainMachineDesignRelationshipTreeNode;
import gov.anl.aps.cdb.portal.model.ItemDomainMachineDesignTreeNode;
import gov.anl.aps.cdb.portal.model.ItemGenericLazyDataModel;
import gov.anl.aps.cdb.portal.model.db.entities.Item;
import gov.anl.aps.cdb.portal.model.db.entities.ItemDomainMachineDesign;
import gov.anl.aps.cdb.portal.model.db.entities.ItemElement;
import gov.anl.aps.cdb.portal.model.db.entities.ItemElementRelationship;
import gov.anl.aps.cdb.portal.utilities.SessionUtility;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.primefaces.event.NodeSelectEvent;
import org.primefaces.model.TreeNode;

public abstract class ItemDomainMachineDesignRelationshipBaseController<MachineRelationshipControllerUtility extends ItemDomainMachineDesignRelationshipBaseControllerUtility> extends ItemDomainMachineDesignBaseController<ItemDomainMachineDesignRelationshipTreeNode, MachineRelationshipControllerUtility, ItemGenericLazyDataModel, ItemDomainMachineDesignSettings> {

    private static final Logger LOGGER = LogManager.getLogger(ItemDomainMachineDesignRelationshipBaseController.class.getName());

    private ItemDomainMachineDesign machineRelatedByCurrent;
    private ItemDomainMachineDesignTreeNode selectedMachineRelatedByCurrentNode = null;
    private boolean displaySelectMachineRelatedByCurrent;

    private ItemDomainMachineDesignTreeNode standardMachineDesignRootTreeNode;

    private ItemDomainMachineDesignRelationshipTreeNode removeMachineDesignRootTreeNode;
    private ItemElement removeTreeLinkElement;

    protected abstract EntityTypeName getRelationshipMachineEntityType();
    
    @Override
    public ItemGenericLazyDataModel createItemLazyDataModel() {
        return new ItemGenericLazyDataModel(getEntityDbFacade(), getDefaultDomain(), settingObject);
    }

    public List<ItemDomainMachineDesign> getMachineElementsRelatedToCurrent() {
        ItemDomainMachineDesign current = getCurrent();
        List<ItemDomainMachineDesign> machineElementsRelatedToCurrent = null;
        if (current != null) {
            ItemElementRelationshipTypeNames relationshipTypeName = getRelationshipTypeName();
            int relationshipId = relationshipTypeName.getDbId();
            if (isScopedByTree()) {
                // Not cached on the entity; the item may appear in several trees.
                ItemElement treeLinkElement = getSelectedTreeLinkElement();
                Integer linkElementId = treeLinkElement != null ? treeLinkElement.getId() : null;
                return itemDomainMachineDesignFacade.fetchRelationshipChildrenItems(current.getId(), relationshipId, null, linkElementId);
            }

            machineElementsRelatedToCurrent = current.getMachineElementsRelatedToThis();

            if (machineElementsRelatedToCurrent == null) {
                machineElementsRelatedToCurrent = itemDomainMachineDesignFacade.fetchRelationshipChildrenItems(current.getId(), relationshipId);

                current.setMachineElementsRelatedToThis(machineElementsRelatedToCurrent);
            }
        }

        return machineElementsRelatedToCurrent;
    }

    @Override
    public boolean isDisplayListConfigurationTreeSelectable() {
        // Left tree picks the node to add related machines to.
        return displaySelectMachineRelatedByCurrent || super.isDisplayListConfigurationTreeSelectable();
    }

    @Override
    public void listConfigurationTreeNodeSelected() {
        super.listConfigurationTreeNodeSelected();
        if (displaySelectMachineRelatedByCurrent) {
            updateCurrentUsingSelectedItemInTreeTable();
            relationshipTargetChanged();
        }
    }

    /**
     * Called when the node that related machines are added to changes.
     */
    protected void relationshipTargetChanged() {
    }

    public ItemDomainMachineDesign getRelationshipTarget() {
        if (getSelectedItemInListTreeTable() == null) {
            return null;
        }
        return getCurrent();
    }

    @Override
    public void resetListConfigurationVariables() {
        super.resetListConfigurationVariables();
        displaySelectMachineRelatedByCurrent = false;
    }

    @Override
    public void resetListDataModel() {
        super.resetListDataModel();
        standardMachineDesignRootTreeNode = null;
    }

    public void prepareRemoveMachinedRelatedRelationship() {
        updateCurrentUsingSelectedItemInTreeTable();
        ItemDomainMachineDesign current = getCurrent();

        removeTreeLinkElement = getSelectedTreeLinkElement();
        removeMachineDesignRootTreeNode = new ItemDomainMachineDesignRelationshipTreeNode(current, getDefaultDomain(), getEntityDbFacade(), getRelationshipTypeName(), getRelationshipMachineEntityType(), false, true, removeTreeLinkElement);
    }

    public void removeMachinedRelatedRelationship() {
        List<ItemElementRelationship> relationshipsToDestroy = new ArrayList<>();
        ItemDomainMachineDesign current = getCurrent();

        removeRelationshipHiearchically(current, relationshipsToDestroy, true);

        ItemElementRelationshipController instance = ItemElementRelationshipController.getInstance();

        try {
            for (ItemElementRelationship ier : relationshipsToDestroy) {
                instance.destroy(ier);
            }
        } catch (RuntimeException ex) {
            LOGGER.error(ex);
            SessionUtility.addErrorMessage("Error", ex.getMessage());
        }

        resetListConfigurationVariables();
        resetListDataModel();
    }

    private void removeRelationshipHiearchically(ItemDomainMachineDesign machine, List<ItemElementRelationship> relationshipsToDestroy, boolean first) {
        ItemElementRelationshipTypeNames relationshipTypeName = getRelationshipTypeName();
        String relationshipName = relationshipTypeName.getValue();
        if (first) {
            // When it goes from control element to machine element
            List<ItemElementRelationship> itemElementRelationshipList = machine.getItemElementRelationshipList();

            for (int i = 0; i < itemElementRelationshipList.size(); i++) {
                ItemElementRelationship ier = itemElementRelationshipList.get(i);
                if (ier.getRelationshipType().getName().equals(relationshipName)
                        && Objects.equals(ier.getLinkItemElement(), removeTreeLinkElement)) {
                    ItemDomainMachineDesignBaseTreeNode selectedItemInListTreeTable = getSelectedItemInListTreeTable();
                    ItemElement element = selectedItemInListTreeTable.getParent().getElement();
                    Item containedItem = element.getContainedItem();
                    ItemElement parentSelfElement = containedItem.getSelfElement();
                    ItemElement secondItemElement = ier.getSecondItemElement();

                    if (parentSelfElement.equals(secondItemElement)) {
                        itemElementRelationshipList.remove(i);
                        relationshipsToDestroy.add(ier);
                        break;
                    }
                }
            }
        }

        // When it goes from machine element to machine element (children) 
        List<ItemElementRelationship> itemElementRelationshipList = machine.getItemElementRelationshipList1();
        for (int i = 0; i < itemElementRelationshipList.size(); i++) {
            ItemElementRelationship ier = itemElementRelationshipList.get(i);
            if (ier.getRelationshipType().getName().equals(relationshipName)
                    && Objects.equals(ier.getLinkItemElement(), removeTreeLinkElement)) {
                ItemElement firstItemElement = ier.getFirstItemElement();
                Item parentItem = firstItemElement.getParentItem();
                ItemDomainMachineDesign parentMachine = (ItemDomainMachineDesign) parentItem;
                relationshipsToDestroy.add(ier);
                itemElementRelationshipList.remove(i);
                removeRelationshipHiearchically(parentMachine, relationshipsToDestroy, false);
            }
        }
    }

    public void prepareSelectMachinedRelatedByNode() {
        prepareAddNewMachineDesignListConfiguration();
        displaySelectMachineRelatedByCurrent = true;
        machineRelatedByCurrent = null;
        selectedMachineRelatedByCurrentNode = null;
        relationshipTargetChanged();
    }

    // Panel stays open after each add so more relationships can be added.
    public void saveSelectedMachineRelatedByCurrent() {
        if (machineRelatedByCurrent == null) {
            SessionUtility.addWarningMessage("No machine element selected", "Please select machine and try again.");
            return;
        }

        updateCurrentUsingSelectedItemInTreeTable();

        if (getCurrent() == null) {
            SessionUtility.addWarningMessage("No node selected", "Select a node in the hierarchy on the left and try again.");
            return;
        }
        if (!isSelectedItemInListTreeViewWriteable()) {
            SessionUtility.addWarningMessage("Not permitted", "You do not have permission to modify " + getCurrent().getName() + ".");
            return;
        }

        try {
            performApplyRelationship();
        } catch (CdbException ex) {
            LOGGER.error(ex);
            SessionUtility.addErrorMessage("Error", ex.getMessage());

            return;
        }

        // Keep the machine selection tree (and its filters) across the refresh.
        ItemDomainMachineDesignTreeNode selectionTree = standardMachineDesignRootTreeNode;

        update();

        resetListDataModel();
        standardMachineDesignRootTreeNode = selectionTree;
        expandToSelectedTreeNodeAndSelect();
    }

    protected void performApplyRelationship() throws InvalidArgument, InvalidObjectState {
        ItemDomainMachineDesignRelationshipBaseControllerUtility controllerUtility = getControllerUtility();
        controllerUtility.applyRelationship(machineRelatedByCurrent, getCurrent(), null, getSelectedTreeLinkElement());
    }

    public void moveSelectedRelationshipUp() {
        moveSelectedRelationship(true);
    }

    public void moveSelectedRelationshipDown() {
        moveSelectedRelationship(false);
    }

    // Reorders the selected related node among its siblings in the current tree.
    private void moveSelectedRelationship(boolean moveUp) {
        ItemDomainMachineDesignBaseTreeNode selectedNode = getSelectedItemInListTreeTable();
        if (selectedNode == null || selectedNode.getParent() == null || selectedNode.getParent().getElement() == null) {
            SessionUtility.addWarningMessage("No relationship selected", "Select a related node and try again.");
            return;
        }
        ItemDomainMachineDesignBaseTreeNode parentNode = selectedNode.getParent();
        Item childItem = selectedNode.getElement().getContainedItem();
        Item parentItem = parentNode.getElement().getContainedItem();
        if (!(childItem instanceof ItemDomainMachineDesign) || !(parentItem instanceof ItemDomainMachineDesign)) {
            SessionUtility.addWarningMessage("Invalid selection", "Only related machine elements can be moved.");
            return;
        }
        ItemDomainMachineDesign parentMachine = (ItemDomainMachineDesign) parentItem;

        ItemElement treeLinkElement = getSelectedTreeLinkElement();
        if (isScopedByTree() && treeLinkElement == null) {
            SessionUtility.addWarningMessage("Invalid selection", "Could not determine the relationship hierarchy of the selected node.");
            return;
        }

        ItemDomainMachineDesignRelationshipBaseControllerUtility controllerUtility = getControllerUtility();
        try {
            controllerUtility.moveTreeChildRelationship(parentMachine, (ItemDomainMachineDesign) childItem, treeLinkElement, moveUp);
        } catch (CdbException | RuntimeException ex) {
            LOGGER.error(ex);
            SessionUtility.addErrorMessage("Error", ex.getMessage());
            return;
        }

        // Swap with the neighboring related node in place to keep expansion state.
        List<TreeNode> siblings = parentNode.getChildren();
        int index = siblings.indexOf(selectedNode);
        int neighborIndex = -1;
        int step = moveUp ? -1 : 1;
        for (int i = index + step; i >= 0 && i < siblings.size(); i += step) {
            if (ItemDomainMachineDesignRelationshipTreeNode.MachineTreeRelationshipConfiguration.RELATIONSHIP_CHILD_NODE_TYPE.equals(siblings.get(i).getType())) {
                neighborIndex = i;
                break;
            }
        }
        if (index < 0 || neighborIndex < 0) {
            resetListDataModel();
            return;
        }
        siblings.remove(index);
        siblings.add(neighborIndex, selectedNode);
    }

    protected boolean isScopedByTree() {
        ItemDomainMachineDesignRelationshipBaseControllerUtility controllerUtility = getControllerUtility();
        return controllerUtility.isScopedByTree();
    }

    // Generic relationship tree (top-level node self element) of the selected tree node.
    protected ItemElement getSelectedTreeLinkElement() {
        if (!isScopedByTree()) {
            return null;
        }
        ItemDomainMachineDesignBaseTreeNode selectedNode = getSelectedItemInListTreeTable();
        if (selectedNode instanceof ItemDomainMachineDesignRelationshipTreeNode) {
            return ((ItemDomainMachineDesignRelationshipTreeNode) selectedNode).getTreeLinkElement();
        }
        return null;
    }

    @Override
    protected final ItemDomainMachineDesign performItemRedirection(ItemDomainMachineDesign item, String paramString, boolean forceRedirection) {
        boolean matchEntityType = isMachineDesignAndEntityType(item, getRelationshipMachineEntityType());
        if (matchEntityType) {
            setCurrent(item);
            prepareView(item);
            resetListDataModel();
            return item;
        }

        // Do default action. 
        return super.performItemRedirection(item, paramString, forceRedirection); //To change body of generated methods, choose Tools | Templates.
    }

    @Override
    protected final void prepareEntityView(ItemDomainMachineDesign entity) {
        processPreRenderList();
        boolean matchEntityType = isMachineDesignAndEntityType(entity, getRelationshipMachineEntityType());
        if (matchEntityType) {
            loadViewModeUrlParameter();
        }
    }

    @Override
    public void processPreRenderList() {
        super.processPreRenderList();

        String paramValue = SessionUtility.getRequestParameterValue("id");

        if (paramValue != null) {
            Integer idParam = Integer.parseInt(paramValue);
            ItemDomainMachineDesign result = itemDomainMachineDesignFacade.find(idParam);

            if (result != null) {
                ItemDomainMachineDesignRelationshipTreeNode machineDesignTreeRootTreeNode = getMachineDesignTreeRootTreeNode();
                expandToSpecificMachineDesignItemByRelationship(getRelationshipTypeName(), machineDesignTreeRootTreeNode, result, isScopedByTree());
            }
        }
    }

    public String showInHousingHierarchyForSelectedTreeNode() {
        updateCurrentUsingSelectedItemInTreeTable();

        ItemDomainMachineDesign item = getCurrent();

        if (item != null) {
            String redirect = "/views/itemDomainMachineDesign/list";
            redirect += "?id=" + item.getId() + "&faces-redirect=true";
            return redirect;
        }

        SessionUtility.addErrorMessage("Error", "Cannot load details for a non machine design.");
        return null;
    }

    @Override
    public ItemDomainMachineDesignRelationshipTreeNode loadMachineDesignRootTreeNode(List<ItemDomainMachineDesign> itemsWithoutParents) {
        ItemDomainMachineDesignRelationshipTreeNode rootTreeNode = new ItemDomainMachineDesignRelationshipTreeNode(
                itemsWithoutParents,
                getDefaultDomain(),
                getEntityDbFacade(),
                getRelationshipTypeName(),
                getRelationshipMachineEntityType(),
                isScopedByTree()
        );

        return rootTreeNode;
    }

    @Override
    public ItemDomainMachineDesignRelationshipTreeNode createMachineTreeNodeInstance() {
        return new ItemDomainMachineDesignRelationshipTreeNode();
    }

    public void machineRelatedByCurrentItemSelected(NodeSelectEvent nodeSelection) {
        machineRelatedByCurrent = getMachineFromNodeSelectEvent(nodeSelection);
    }

    public ItemDomainMachineDesignTreeNode getStandardMachineDesignRootTreeNode() {
        if (standardMachineDesignRootTreeNode == null) {
            List<ItemDomainMachineDesign> defaultTopLevelMachineList = super.getDefaultTopLevelMachineList();
            standardMachineDesignRootTreeNode = new ItemDomainMachineDesignTreeNode(defaultTopLevelMachineList, getDefaultDomain(), getEntityDbFacade(), settingObject);
        }
        return standardMachineDesignRootTreeNode;
    }

    public void setStandardMachineDesignRootTreeNode(ItemDomainMachineDesignTreeNode standardMachineDesignRootTreeNode) {
        this.standardMachineDesignRootTreeNode = standardMachineDesignRootTreeNode;
    }

    public ItemDomainMachineDesignTreeNode getSelectedMachineRelatedByCurrentNode() {
        return selectedMachineRelatedByCurrentNode;
    }

    public void setSelectedMachineRelatedByCurrentNode(ItemDomainMachineDesignTreeNode SelectedMachineRelatedByCurrentNode) {
        this.selectedMachineRelatedByCurrentNode = SelectedMachineRelatedByCurrentNode;
    }

    public ItemDomainMachineDesignRelationshipTreeNode getRemoveMachineDesignRootTreeNode() {
        return removeMachineDesignRootTreeNode;
    }

    public void setRemoveMachineDesignRootTreeNode(ItemDomainMachineDesignRelationshipTreeNode removeMachineDesignRootTreeNode) {
        this.removeMachineDesignRootTreeNode = removeMachineDesignRootTreeNode;
    }

    public boolean isDisplaySelectMachineRelatedByCurrent() {
        return displaySelectMachineRelatedByCurrent;
    }

    public ItemDomainMachineDesign getMachineRelatedByCurrent() {
        return machineRelatedByCurrent;
    }

    public void setMachineRelatedByCurrent(ItemDomainMachineDesign machineRelatedByCurrent) {
        this.machineRelatedByCurrent = machineRelatedByCurrent;
    }

    protected final ItemElementRelationshipTypeNames getRelationshipTypeName() {
        ItemDomainMachineDesignRelationshipBaseControllerUtility controllerUtility = getControllerUtility();
        return controllerUtility.getRelationshipTypeName();
    }

    @Override
    public boolean isCurrentViewIsStandard() {
        // Disable favorites + drag & drop
        return false;
    }

    @Override
    public boolean getMachineHasHousingColumn() {
        return true;
    }

    @Override
    public boolean getEntityDisplayTemplates() {
        return false;
    }

    @Override
    public boolean getEntityDisplayDeletedItems() {
        return false;
    }

    @Override
    public boolean getEntityDisplayImportButton() {
        return false; 
    }

}
