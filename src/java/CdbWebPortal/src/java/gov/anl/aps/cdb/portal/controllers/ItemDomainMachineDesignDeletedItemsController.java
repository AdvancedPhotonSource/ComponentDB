/*
 * Copyright (c) UChicago Argonne, LLC. All rights reserved.
 * See LICENSE file.
 */
package gov.anl.aps.cdb.portal.controllers;

import gov.anl.aps.cdb.common.constants.CdbRole;
import gov.anl.aps.cdb.mqtt.CdbMqttTopic;
import gov.anl.aps.cdb.common.exceptions.CdbException;
import gov.anl.aps.cdb.portal.constants.EntityTypeName;
import gov.anl.aps.cdb.portal.controllers.settings.ItemDomainMachineDesignDeletedItemSettings;
import gov.anl.aps.cdb.portal.controllers.settings.ItemDomainMachineDesignSettings;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignDeletedControllerUtility;
import gov.anl.aps.cdb.portal.model.ItemDomainMachineDesignTreeNode;
import gov.anl.aps.cdb.portal.model.ItemGenericLazyDataModel;
import gov.anl.aps.cdb.portal.model.db.entities.Item;
import gov.anl.aps.cdb.portal.model.db.entities.ItemDomainMachineDesign;
import gov.anl.aps.cdb.portal.model.db.entities.ItemElement;
import gov.anl.aps.cdb.portal.model.db.entities.UserInfo;
import gov.anl.aps.cdb.portal.utilities.AuthorizationUtility;
import gov.anl.aps.cdb.portal.utilities.SessionUtility;
import java.util.ArrayList;
import java.util.List;
import jakarta.enterprise.context.SessionScoped;
import jakarta.faces.model.ListDataModel;
import jakarta.inject.Named;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.primefaces.model.DefaultTreeNode;
import org.primefaces.model.TreeNode;

/**
 *
 * @author craig
 */
@Named(ItemDomainMachineDesignDeletedItemsController.CONTROLLER_NAMED)
@SessionScoped
public class ItemDomainMachineDesignDeletedItemsController extends ItemDomainMachineDesignBaseController<ItemDomainMachineDesignTreeNode, ItemDomainMachineDesignDeletedControllerUtility, ItemGenericLazyDataModel, ItemDomainMachineDesignDeletedItemSettings> {

    public final static String CONTROLLER_NAMED = "itemDomainMachineDesignDeletedItemsController";
    private static final Logger LOGGER = LogManager.getLogger(ItemDomainMachineDesignDeletedItemsController.class.getName());

    private final static String pluginItemMachineDesignSectionsName = "itemMachineDesignDeletedItemsDetailsViewSections";

    private String restoreDeletedItemMessage;

    private String permanentlyRemoveConfirmationName = null;
    private TreeNode permanentlyRemoveNode = new DefaultTreeNode();
    private String permanentlyRemoveDisplayName = null;
    private String permanentlyRemoveMessage = null;
    
    @Override
    public ItemGenericLazyDataModel createItemLazyDataModel() {
        return new ItemGenericLazyDataModel(getEntityDbFacade(), getDefaultDomain(), settingObject);
    }

    @Override
    public String getItemListPageTitle() {
        return "Deleted Machine Elements";
    }

    @Override
    public boolean isDisplayRowExpansionForItem(Item item) {
        return super.isDisplayRowExpansionForItem(item); //To change body of generated methods, choose Tools | Templates.
    }

    public static ItemDomainMachineDesignDeletedItemsController getInstance() {
        if (SessionUtility.runningFaces()) {
            return (ItemDomainMachineDesignDeletedItemsController) SessionUtility.findBean(CONTROLLER_NAMED);
        } else {
            return null;
        }
    }

    @Override
    protected ItemDomainMachineDesignDeletedItemSettings createNewSettingObject() {
        return new ItemDomainMachineDesignDeletedItemSettings(this);
    }

    @Override
    public String getPluginItemMachineDesignSectionsName() {
        return pluginItemMachineDesignSectionsName;
    }

    @Override
    public void createListDataModel() {
        List<ItemDomainMachineDesign> itemList = getAllObjectList();
        ListDataModel newListDataModel = new ListDataModel(itemList);
        setListDataModel(newListDataModel);
    }

    @Override
    public List<ItemDomainMachineDesign> getDefaultTopLevelMachineList() {
        List<ItemDomainMachineDesign> itemsWithoutParents;
        itemsWithoutParents = getEntityDbFacade().findByDomainNameWithNoParentsAndWithEntityType(
                getDefaultDomainName(), EntityTypeName.deleted.getValue());
        return itemsWithoutParents;
    }

    @Override
    public String list() {
        return "deletedItemsList.xhtml?faces-redirect=true";
    }

    @Override
    public String viewForCurrentEntity() {
        ItemDomainMachineDesign current = getCurrent();
        return "viewDeletedItem?id=" + current.getId() + "&faces-redirect=true";
    }

    @Override
    protected String getViewPath() {
        return "/views/itemDomainMachineDesign/deletedItemsList.xhtml";
    }

    @Override
    protected void prepareEntityView(ItemDomainMachineDesign entity) {
        if ((entity != null) && (entity.getIsItemDeleted())) {
            loadViewModeUrlParameter();
            return;
        }
        super.prepareEntityView(entity);
    }

    @Override
    protected ItemDomainMachineDesign performItemRedirection(ItemDomainMachineDesign item, String paramString, boolean forceRedirection) {
        if ((item != null) && (item.getIsItemDeleted())) {
            setCurrent(item);
            prepareView(item);
            return item;
        }

        // Do default action. 
        return super.performItemRedirection(item, paramString, forceRedirection); //To change body of generated methods, choose Tools | Templates.
    }

    /**
     * Returns value model for message in restore deleted item dialog.
     */
    public String getRestoreDeletedItemMessage() {
        return restoreDeletedItemMessage;
    }

    /**
     * Prepares dialog for restoring deleted item.
     */
    public void prepareRestoreDeletedItem() {

        updateCurrentUsingSelectedItemInTreeTable();
        ItemDomainMachineDesign itemToRestore = findById(getCurrent().getId());
        if (itemToRestore == null) {
            return;
        }                

        String itemType;
        if (itemToRestore.getIsItemTemplate()) {
            itemType = "machine template";
        } else if (itemToRestore.getIsItemInventory()) {
            itemType = "machine inventory";
        } else if (itemToRestore.isItemControl()) {
            itemType = "machine control"; 
        } else if (ItemDomainMachineDesign.isItemRelationship(itemToRestore)) {
            itemType = "machine relationship";
        }else {
            itemType = "regular machine item";
        }

        restoreDeletedItemMessage = "Click 'Yes' to restore '"
                + itemToRestore.getName()
                + "' to " + itemType + " list. Click 'No' to cancel."
                + " NOTE: items restored from trash will appear as top-level items and not within their original container.";

    }

    /**
     * Executes action for restore deleted item dialog.
     */
    public void restoreDeletedItem() {

        ItemDomainMachineDesign itemToRestore = findById(getCurrent().getId());
        if (itemToRestore == null) {
            return;
        }

        // collect list of items to restore
        List<ItemDomainMachineDesign> itemsToRestore = new ArrayList<>();
        List<ItemElement> elementsToRestore = new ArrayList<>();
        collectItemsFromHierarchy(itemToRestore, itemsToRestore, elementsToRestore, true, true);

        // check permissions for all items
        CdbRole sessionRole = (CdbRole) SessionUtility.getRole();
        UserInfo sessionUser = (UserInfo) SessionUtility.getUser();
        if (sessionRole != CdbRole.ADMIN) {
            for (ItemDomainMachineDesign item : itemsToRestore) {
                if (!AuthorizationUtility.isEntityWriteableByUser(item, sessionUser)) {
                    SessionUtility.addErrorMessage("Error", "Current user does not have permission to restore selected items");
                    return;
                }
            }
        }

        prepareTrashChanges(itemsToRestore, itemToRestore,
                CdbMqttTopic.MACHINE_DESIGN_RESTORE, true);
        // remove 'deleted' entity type for all items
        for (ItemDomainMachineDesign item : itemsToRestore) {
            item.unsetIsDeleted();
        }

        try {
            updateList(itemsToRestore);
        } catch (CdbException ex) {
            // handled adequately by thrower
            return;
        }

        // reset data models to refresh list views with changes (this
        // controller's models are reset by update/updateList())
        ItemController itemDomainController = itemToRestore.getItemDomainController();
        itemDomainController.resetList(); 
    }

    public String getPermanentlyRemoveConfirmationName() {
        return permanentlyRemoveConfirmationName;
    }

    public void setPermanentlyRemoveConfirmationName(String permanentlyRemoveConfirmationName) {
        this.permanentlyRemoveConfirmationName = permanentlyRemoveConfirmationName;
    }

    public String getPermanentlyRemoveDisplayName() {
        return permanentlyRemoveDisplayName;
    }

    public String getPermanentlyRemoveMessage() {
        return permanentlyRemoveMessage;
    }

    public TreeNode getPermanentlyRemoveNode() {
        return permanentlyRemoveNode;
    }

    /**
     * Prepares dialog for permanently remove operation.
     */
    public void preparePermanentlyRemove(String onSuccessCommand) throws Exception {
        updateCurrentUsingSelectedItemInTreeTable();
        ItemDomainMachineDesign itemToRemove = findById(getCurrent().getId());
        Boolean isItemDeleted = itemToRemove.getIsItemDeleted();
        if (isItemDeleted) {          
            permanentlyRemoveNode = null;
            permanentlyRemoveDisplayName = itemToRemove.getName();
            permanentlyRemoveMessage = "'" + itemToRemove.getName() + "'";
            if (!itemToRemove.getItemElementDisplayList().isEmpty()) {
                permanentlyRemoveMessage = permanentlyRemoveMessage
                        + " and its children (hierarchy shown at right)";
                permanentlyRemoveNode = new DefaultTreeNode();
                prepareItemHierarchyTree(permanentlyRemoveNode, itemToRemove);
            }        
            
            SessionUtility.executeRemoteCommand(onSuccessCommand);
            return;             
        }
        
        SessionUtility.addErrorMessage("Not Deleted", "Cannot permanently remove item because it is not deleted.");
        setCurrent(null);
    }

    /**
     * Executes permanently remove operation triggered by dialog 'Yes' button.
     */
    public void permanentlyRemove() {

        ItemDomainMachineDesign rootItemToDelete = findById(getCurrent().getId());;
        if (rootItemToDelete == null) {
            return;
        }

        // check for match on item name entered by user in confirmation dialog
        if (!getPermanentlyRemoveConfirmationName().equals(rootItemToDelete.getName())) {
            SessionUtility.addErrorMessage("Error", "Item name entered by user: "
                    + getPermanentlyRemoveConfirmationName()
                    + " does not match selected item: "
                    + rootItemToDelete.getName());
            return;
        }

        // collect list of items to delete
        List<ItemDomainMachineDesign> itemsToDelete = new ArrayList<>();
        List<ItemElement> elementsToDelete = new ArrayList<>();
        collectItemsFromHierarchy(rootItemToDelete, itemsToDelete, elementsToDelete, true, false);

        // admin permission required
        CdbRole sessionRole = (CdbRole) SessionUtility.getRole();
        if (sessionRole != CdbRole.ADMIN) {
            SessionUtility.addErrorMessage("Error", "Admin permission required to permanently delete item");
            return;
        }

        // mark ItemElements for relationships in hierarchy for deletion and
        // remove from parent and child items, and find container item
        ItemDomainMachineDesign containerItem = null;
        for (ItemElement ie : elementsToDelete) {
            Item childItem = ie.getContainedItem();
            Item ieParentItem = ie.getParentItem();
//            childItem.getItemElementMemberList().remove(ie);
            ieParentItem.removeItemElement(ie);
            ie.setMarkedForDeletion(true);
            if (childItem.equals(rootItemToDelete)) {
                containerItem = (ItemDomainMachineDesign) ieParentItem;
            }
        }

        destroyList(itemsToDelete, containerItem);

        setPermanentlyRemoveConfirmationName(null);
        permanentlyRemoveNode = null;
    }

    @Override
    protected ItemDomainMachineDesignDeletedControllerUtility createControllerUtilityInstance() {
        return new ItemDomainMachineDesignDeletedControllerUtility();
    }

    @Override
    public ItemDomainMachineDesignTreeNode getCurrentMachineDesignListRootTreeNode() {
        // Ensure that only the main machine design list is loaded. 
        return getMachineDesignTreeRootTreeNode(); 
    }

    @Override
    public ItemDomainMachineDesignTreeNode loadMachineDesignRootTreeNode(List<ItemDomainMachineDesign> itemsWithoutParents) {
        ItemDomainMachineDesignTreeNode rootTreeNode = new ItemDomainMachineDesignTreeNode(itemsWithoutParents, getDefaultDomain(), getEntityDbFacade(), settingObject);

        return rootTreeNode;
    }

    @Override
    public ItemDomainMachineDesignTreeNode createMachineTreeNodeInstance() {
        return new ItemDomainMachineDesignTreeNode();
    }
}
