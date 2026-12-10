/*
 * Copyright (c) UChicago Argonne, LLC. All rights reserved.
 * See LICENSE file.
 */
package gov.anl.aps.cdb.portal.model.db.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import gov.anl.aps.cdb.common.exceptions.CdbException;
import gov.anl.aps.cdb.portal.constants.EntityTypeName;
import gov.anl.aps.cdb.portal.constants.ItemDomainName;
import gov.anl.aps.cdb.portal.controllers.EntityTypeController;
import gov.anl.aps.cdb.portal.controllers.ItemController;
import gov.anl.aps.cdb.portal.controllers.ItemDomainMachineDesignControlController;
import gov.anl.aps.cdb.portal.controllers.ItemDomainMachineDesignController;
import gov.anl.aps.cdb.portal.controllers.ItemDomainMachineDesignDeletedItemsController;
import gov.anl.aps.cdb.portal.controllers.ItemDomainMachineDesignIOCController;
import gov.anl.aps.cdb.portal.controllers.ItemDomainMachineDesignInventoryController;
import gov.anl.aps.cdb.portal.controllers.ItemDomainMachineDesignPowerController;
import gov.anl.aps.cdb.portal.controllers.ItemDomainMachineDesignRelationshipController;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignBaseControllerUtility;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignControlControllerUtility;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignControllerUtility;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignDeletedControllerUtility;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignIOCControllerUtility;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignInventoryControllerUtility;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignPowerControllerUtility;
import gov.anl.aps.cdb.portal.controllers.utilities.ItemDomainMachineDesignRelationshipControllerUtility;
import gov.anl.aps.cdb.mqtt.metadata.MachineAddChange;
import gov.anl.aps.cdb.mqtt.metadata.MachineAssignedItemChange;
import gov.anl.aps.cdb.mqtt.metadata.MachineRepresentedElementChange;
import gov.anl.aps.cdb.mqtt.metadata.MachineTrashChange;
import gov.anl.aps.cdb.portal.utilities.SearchResult;
import gov.anl.aps.cdb.portal.view.objects.KeyValueObject;
import gov.anl.aps.cdb.portal.view.objects.MachineDesignConnectorListObject;
import gov.anl.aps.cdb.portal.view.objects.MachineDesignControlRelationshipListObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import jakarta.faces.model.DataModel;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 *
 * @author djarosz
 */
@Entity
@DiscriminatorValue(value = ItemDomainName.MACHINE_DESIGN_ID + "")
public class ItemDomainMachineDesign extends LocatableStatusItem {

    private static final Logger LOGGER = LogManager.getLogger(ItemDomainMachineDesign.class.getName());
    public final static String MD_INTERNAL_STATUS_PROPERTY_TYPE = "Machine Design Status";

    private transient List<ItemElement> combinedItemElementList;
    private transient ItemElement combinedItemElementListParentElement;

    private transient ItemDomainMachineDesign importMdItem = null;
    private transient ItemDomainMachineDesign importParent = null;
    private transient String importPath = null;
    private transient String importParentPath = null;
    private transient Item importAssignedItem = null;
    private transient String importAssemblyPart = null;
    private transient Boolean importIsInstalled = null;
    private transient boolean importIsInstalledLoaded = false;
    private transient String importTemplateAndParameters = null;
    private transient Float importSortOrder = null;
    private transient String moveToTrashErrorMsg = null;
    private transient MachineAssignedItemChange pendingAssignedItemChange;
    private transient MachineRepresentedElementChange pendingRepresentedElementChange;
    private transient MachineTrashChange pendingTrashChange;
    private transient List<MachineAddChange> pendingMachineAddChanges;
    private transient String moveToTrashWarningMsg = null;

    private transient ItemElement currentHierarchyItemElement;

    private transient ItemElement parentMachineElement;

    private transient boolean filterMachineNode = true;
    private transient boolean skipSetfilterMachineNode = false;
    
    private transient List<Item> itemsCreatedFromThisTemplateItemWithUnfulfilledReferences = null;
    private transient boolean acknowledgeMultiEditFulfillment = false; 

    private transient List<MachineDesignControlRelationshipListObject> controlRelationshipList; 
    
    // collection of ItemElements for facade to create when updating this machine design item
    private transient List<ItemElement> elementsToCreate = null;
    
    // collection of machine design items to update when updating this machine design item
    private transient List<ItemDomainMachineDesign> itemsToUpdate = null;   
    
    // Encapsulated matadata for IOC type machines. 
    private transient ItemMetadataIOC iocInfo; 

    // <editor-fold defaultstate="collapsed" desc="Controller variables for current.">        
    private transient List<ItemElementRelationship> relatedMAARCRelationshipsForCurrent = null;
    private transient EntityInfo entityInfoBranchUpdate = null; 
    private transient List<MachineDesignConnectorListObject> mdConnectorList;
    private transient ItemDomainMachineDesign newMdInventoryItem = null;

    // Relationship machine elements 
    private transient List<ItemDomainMachineDesign> machineElementsRelatedToThis = null;

    // Variable to hold a parent machine design reference pending creation of parent element.
    private transient ItemDomainMachineDesign parentMachineDesignPlaceholder;

    private transient Boolean isItemIOC;

    // <editor-fold defaultstate="collapsed" desc="Element edit variables ">
    private transient Item inventoryForElement = null;
    private transient boolean inventoryIsInstalled = true;
    private transient String qrIdForAssignedItem = null; 
    private transient Item catalogForElement = null;
    private transient Item originalForElement = null;
    protected transient DataModel installedInventorySelectionForCurrentElement;
    protected transient DataModel machineDesignTemplatesSelectionList;
    protected transient DataModel topLevelMachineDesignSelectionList;
    private transient List<KeyValueObject> machineDesignNameList = null;
    private transient String machineDesignName = null;
    private transient boolean displayCreateMachineDesignFromTemplateContent = false;
    // </editor-fold>   
    // </editor-fold>   

    @Override
    public Item createInstance() {
        return new ItemDomainMachineDesign();
    }
    
    @JsonIgnore
    public List<Item> getItemsCreatedFromThisTemplateItemWithUnfulfilledReferences() {
        if (itemsCreatedFromThisTemplateItemWithUnfulfilledReferences == null) {
            itemsCreatedFromThisTemplateItemWithUnfulfilledReferences = getItemsCreatedFromThisTemplateItem();
            
            if (getIsItemTemplate()) {
                List<ItemElement> itemElementMemberList1 = getItemElementMemberList();
                for (ItemElement ie : itemElementMemberList1) {
                    Item containedItem = ie.getContainedItem();
                    if (containedItem.equals(this)) {                        
                        // Unfullfilled element
                        ItemDomainMachineDesign mockMachine = new ItemDomainMachineDesign();
                        mockMachine.init(new EntityInfo());
                        mockMachine.setCurrentHierarchyItemElement(ie);
                        mockMachine.setName(getName());
                        Item parentItem = ie.getParentItem();
                        mockMachine.createdFromTemplate = this;                         
                        if (parentItem.getIsItemTemplate()) {
                            continue;
                        }
                        String parentName = parentItem.getName();
                        mockMachine.setDescription("Unfulfilled Element of " + parentName);
                        itemsCreatedFromThisTemplateItemWithUnfulfilledReferences.add(mockMachine);
                    }
                }
            }
        }
        
        return itemsCreatedFromThisTemplateItemWithUnfulfilledReferences; 
    }

    @JsonIgnore
    public List<ItemElement> getCombinedItemElementList(ItemElement element) {
        if (combinedItemElementListParentElement != null) {
            if (!element.equals(combinedItemElementListParentElement)) {
                combinedItemElementList = null;
            }
        } else {
            combinedItemElementList = null;
        }

        if (combinedItemElementList == null) {
            combinedItemElementList = new ArrayList<>();
            combinedItemElementList.addAll(getItemElementDisplayList());
            combinedItemElementListParentElement = element;

            Item containedItem2 = getAssignedItem();
            if (containedItem2 != null) {
                combinedItemElementList.addAll(containedItem2.getItemElementDisplayList());
            }
        }

        return combinedItemElementList;
    }

    @JsonIgnore
    public boolean isAcknowledgeMultiEditFulfillment() {
        return acknowledgeMultiEditFulfillment;
    }

    public void setAcknowledgeMultiEditFulfillment(boolean acknowledgeMultiEditFulfillment) {
        this.acknowledgeMultiEditFulfillment = acknowledgeMultiEditFulfillment;
    }

    @JsonIgnore
    public ItemElement getCurrentHierarchyItemElement() {
        return currentHierarchyItemElement;
    }

    public void setCurrentHierarchyItemElement(ItemElement currentHierarchyItemElement) {
        this.currentHierarchyItemElement = currentHierarchyItemElement;
    }

    @JsonIgnore
    public boolean isFilterMachineNode() {
        return filterMachineNode;
    }

    public void setFilterMachineNode(boolean filterMachineNode) {
        if (skipSetfilterMachineNode) {
            skipSetfilterMachineNode = false;
            return;
        }
        this.filterMachineNode = filterMachineNode;
    }

    public void updateFilterMachineNode(boolean filterMachineNode) {
        this.filterMachineNode = filterMachineNode;
        // GUI will try and override the boolean one time during update. 
        skipSetfilterMachineNode = true;
    }

    @JsonIgnore
    public ItemDomainMachineDesign getParentMachineDesign() {
        ItemElement parentMachineElement = getParentMachineElement();

        if (parentMachineElement != null) {
            return (ItemDomainMachineDesign) parentMachineElement.getParentItem();
        }

        return null;
    }

    @JsonIgnore
    public ItemDomainMachineDesign getParentMachineDesignPlaceholder() {
        return parentMachineDesignPlaceholder;
    }

    public void setParentMachineDesignPlaceholder(ItemDomainMachineDesign parentMachineDesignPlaceholder) {
        this.parentMachineDesignPlaceholder = parentMachineDesignPlaceholder;
    }

    @JsonIgnore
    public ItemElement getParentMachineElement() {
        if (parentMachineElement == null) {
            List<ItemElement> itemElementMemberList = this.getItemElementMemberList();

            if (itemElementMemberList != null) {
                for (ItemElement memberElement : itemElementMemberList) {
                    Item parentItem = memberElement.getParentItem();
                    if (parentItem instanceof ItemDomainMachineDesign) {
                        // Should only be one. 
                        parentMachineElement = memberElement;
                        return parentMachineElement;
                    }
                }
            }
        }

        return parentMachineElement;
    }
    
    @JsonIgnore
    public void setParentMachineElement(ItemElement itemElement) throws CdbException {
        parentMachineElement = null;
        getParentMachineElement();
        if (parentMachineElement != null) {
            throw new CdbException("Already part of machine design hieararchy. Cannot create parent element.");
        }
        
        List<ItemElement> itemElementMemberList = getItemElementMemberList();
        if (itemElementMemberList == null) {
            itemElementMemberList = new ArrayList<>();
            setItemElementMemberList(itemElementMemberList);
        }
        itemElementMemberList.add(itemElement);        
        parentMachineElement = itemElement; 
    }

    @Override
    @JsonIgnore
    protected Item getInheritedItemConnectorParent() {
        return getAssignedItem();
    }

    @Override
    public ItemController getItemDomainController() {
        if (isItemDeleted(this)) {
            return ItemDomainMachineDesignDeletedItemsController.getInstance();
        } else if (isItemInventory(this)) {
            return ItemDomainMachineDesignInventoryController.getInstance();
        } else if (isItemControl(this)) {
            return ItemDomainMachineDesignControlController.getInstance();
        } else if (isItemPower(this)) {
            return ItemDomainMachineDesignPowerController.getInstance();
        } else if (isItemRelationship(this)) {
            return ItemDomainMachineDesignRelationshipController.getInstance();
        } else if (isItemIOC(this)) {
            return ItemDomainMachineDesignIOCController.getInstance(); 
        }
        return ItemDomainMachineDesignController.getInstance();
    }

    @Override
    public ItemDomainMachineDesignBaseControllerUtility getItemControllerUtility() {
        if (isItemControl(this)) {
            return new ItemDomainMachineDesignControlControllerUtility();
        }
        if (isItemPower(this)) {
            return new ItemDomainMachineDesignPowerControllerUtility();
        }
        if (isItemRelationship(this)) {
            return new ItemDomainMachineDesignRelationshipControllerUtility();
        }
        if (isItemDeleted(this)) {
            return new ItemDomainMachineDesignDeletedControllerUtility();
        }
        if (isItemInventory(this)) {
            return new ItemDomainMachineDesignInventoryControllerUtility();
        }
        if (isItemIOC(this)) {
            return new ItemDomainMachineDesignIOCControllerUtility(); 
        }
        return new ItemDomainMachineDesignControllerUtility();
    }

    @Override
    public Item getActiveLocation() {
        if (location != null) {
            return location;
        }
        return membershipLocation;
    }

    @Override
    public String getLocationDetails() {
        return locationDetails;
    }

    @Override
    public void setLocationDetails(String locationDetails) {
        this.locationDetails = locationDetails;
    }

    public boolean getIsItemIOC() {
        if (isItemIOC == null) {
            isItemIOC = isItemIOC(this);
        }

        return isItemIOC;
    }

    /**
     * Relationships of a type where this item is the child (first element),
     * optionally limited to one generic relationship tree (link element).
     */
    @JsonIgnore
    public List<ItemElementRelationship> getRelationshipParentRelationships(int relationshipTypeId, ItemElement treeLinkElement) {
        List<ItemElementRelationship> result = new ArrayList<>();
        List<ItemElementRelationship> ierList = getItemElementRelationshipList();
        if (ierList == null) {
            return result;
        }
        for (ItemElementRelationship ier : ierList) {
            if (!Objects.equals(ier.getRelationshipType().getId(), relationshipTypeId)) {
                continue;
            }
            if (treeLinkElement != null && !Objects.equals(treeLinkElement, ier.getLinkItemElement())) {
                continue;
            }
            result.add(ier);
        }
        return result;
    }

    // Top-most machine in the housing (element) hierarchy.
    @JsonIgnore
    public ItemDomainMachineDesign getTopLevelMachineDesign() {
        ItemDomainMachineDesign top = this;
        ItemDomainMachineDesign parent = top.getParentMachineDesign();
        while (parent != null) {
            top = parent;
            parent = top.getParentMachineDesign();
        }
        return top;
    }

    public static boolean isItemRelationship(Item item) {
        return isItemEntityType(item, EntityTypeName.relationship.getValue());
    }

    public static boolean isItemPower(Item item) {
        return isItemEntityType(item, EntityTypeName.power.getValue());
    }

    public static boolean isItemControl(Item item) {
        return isItemEntityType(item, EntityTypeName.control.getValue());
    }

    public static boolean isItemDeleted(Item item) {
        return isItemEntityType(item, EntityTypeName.deleted.getValue());
    }

    public static boolean isItemInventory(Item item) {
        return isItemEntityType(item, EntityTypeName.inventory.getValue());
    }
    
    public static boolean isItemIOC(Item item) {
        return isItemEntityType(item, EntityTypeName.ioc.getValue());
    }

    @Override
    public String toString() {
        // Only top level machine design will get the special derived from formatting... DerivedItem - [name]
        if (this.getDerivedFromItem() != null) {
            if (this.getParentMachineDesign() != null) {
                return this.getName();
            }
        }

        return super.toString();
    }

    @JsonIgnore
    public void setImportIsTemplate(Boolean importIsTemplate) {
        if (importIsTemplate != null && importIsTemplate) {
            // mark this item as template entity type
            setIsTemplate();
        }
    }

    @JsonIgnore
    public String getImportIsTemplateString() {
        if (isItemTemplate(this)) {
            return "yes";
        } else {
            return "no";
        }
    }

    /**
     * Marks this machine design item as a template EntityType.
     */
    public void setIsTemplate() {
        try {
            List<EntityType> entityTypeList = new ArrayList<>();
            EntityType templateEntity
                    = EntityTypeController.getInstance().
                            findByName(EntityTypeName.template.getValue());
            entityTypeList.add(templateEntity);
            setEntityTypeList(entityTypeList);
        } catch (CdbException ex) {
            String msg = "Exception setting template entity type for: " + getName()
                    + " reason: " + ex.getMessage();
            LOGGER.error("setIsTemplate() " + msg);
        }
    }

    /**
     * Marks this machine design item as a 'deleted' EntityType.
     */
    public void setIsDeleted() {
        try {
            addEntityType(EntityTypeName.deleted.getValue());
        } catch (CdbException ex) {
            String msg = "Exception setting deleted entity type for: " + getName()
                    + " reason: " + ex.getMessage();
            LOGGER.error("setIsDeleted() " + msg);
        }
    }

    /**
     * Removes 'deleted entity type for item.
     */
    public void unsetIsDeleted() {
        removeEntityType(EntityTypeName.deleted.getValue());
    }

    @JsonIgnore
    public ItemDomainMachineDesign getImportMdItem() {
        return importMdItem;
    }

    public void setImportMdItem(ItemDomainMachineDesign item) {
        importMdItem = item;
    }

    @JsonIgnore
    public String getImportContainerString() {
        ItemDomainMachineDesign itemContainer = this.getImportMdItem();
        if (itemContainer != null) {
            return itemContainer.getName();
        } else {
            return "";
        }
    }

    @JsonIgnore
    public String getImportPath() {
        return importPath;
    }

    public void setImportPath(String importPath) {
        this.importPath = importPath;
    }
    
    @JsonIgnore
    public ItemDomainMachineDesign getImportParent() {
        if (importParent == null) {
            importParent = getParentMachineDesign();
        }
        return importParent;
    }
    
    public void setImportParent(ItemDomainMachineDesign importParent) {
        this.importParent = importParent;
    }

    @JsonIgnore
    public String getImportParentPath() {
        if (importParentPath == null) {
            importParentPath = "#" + getParentPath();
        }
        return importParentPath;
    }

    public void setImportParentPath(String importParentPath) {
        this.importParentPath = importParentPath;
    }
    
    @JsonIgnore
    public Item getImportAssignedItem() {
        if (importAssignedItem == null) {
            importAssignedItem = getAssignedItem();
        }
        return importAssignedItem;
    }
    
    public void setImportAssignedItem(Item assignedItem) {
        this.importAssignedItem = assignedItem;
    }
    
    @JsonIgnore
    public String getImportAssignedItemString() {
        Item assignedItem = getImportAssignedItem();
        if (assignedItem == null) {
            return "";
        } else {
            return assignedItem.getName();
        }
    }
    
    @JsonIgnore
    public Boolean getImportIsInstalled() {
        if (!importIsInstalledLoaded) {
            Item assignedItem = getAssignedItem();
            if (assignedItem != null && assignedItem instanceof ItemDomainInventory) {
                importIsInstalled = isIsHoused();
            } else {
                importIsInstalled = null;
            }            
            importIsInstalledLoaded = true;
        }
        return importIsInstalled;
    }
    
    public void setImportIsInstalled(Boolean isInstalled) {
        this.importIsInstalled = isInstalled;
    }

    public String getAlternateName() {
        return getItemIdentifier1();
    }

    public void setAlternateName(String n) {
        setItemIdentifier1(n);
    }

    public ItemElement getAssignedRepresentedElement() {
        ItemElement representsCatalogElement = getRepresentsCatalogElement();
        if (representsCatalogElement != null) {
            ItemDomainMachineDesign parentMachineDesign = getParentMachineDesign();
            if (parentMachineDesign != null) {
                Item assignedItem = parentMachineDesign.getAssignedItem();
                if (assignedItem instanceof ItemDomainInventory) {
                    List<ItemElement> itemElementDisplayList = assignedItem.getItemElementDisplayList();
                    for (ItemElement itemElement : itemElementDisplayList) {
                        ItemElement catalogElementRef = itemElement.getDerivedFromItemElement();
                        if (catalogElementRef.equals(representsCatalogElement)) {
                            return itemElement;
                        }
                    }
                }
                return representsCatalogElement;
            }
        }
        return null;
    }

    public Item getAssignedItem() {
        ItemElement selfElement = getSelfElement();
        if (selfElement == null) {
            return null;
        }
        ItemElement assignedRepresentedElement = getAssignedRepresentedElement();
        if (assignedRepresentedElement != null) {
            Item containedItem = assignedRepresentedElement.getContainedItem();
            if (containedItem != null) {
                // Catalog or inventory item defined. 
                return containedItem;
            }

            ItemElement derivedFromItemElement = assignedRepresentedElement.getDerivedFromItemElement();
            if (derivedFromItemElement != null) {
                // Catalog element 
                return derivedFromItemElement.getContainedItem();
            }
        }

        return selfElement.getContainedItem2();
    }

    public void setAssignedItem(Item item) {
        ItemElement selfElement = getSelfElement();
        selfElement.setContainedItem2(item);
    }

    @JsonIgnore
    public void setPendingAssignedItemChange(Item oldAssignedItem, boolean oldInstalled) {
        pendingAssignedItemChange = new MachineAssignedItemChange(oldAssignedItem, oldInstalled);
    }

    @JsonIgnore
    public MachineAssignedItemChange getPendingAssignedItemChange() {
        return pendingAssignedItemChange;
    }

    @JsonIgnore
    public String getAssignedItemString() {
    if (getAssignedItem() != null) {
            return this.getAssignedItem().getName();
        } else {
            return "";
        }
    }

    @JsonIgnore
    public ItemElement getRepresentsCatalogElement() {
        ItemElement selfElement = getSelfElement();
        if (selfElement != null) {
            ItemElement repElement = selfElement.getRepresentsItemElement();
            return repElement;
        }
        return null;
    }

    public void setRepresentsCatalogElement(ItemElement representsCatalogElement) {
        ItemElement selfElement = getSelfElement();
        selfElement.setRepresentsItemElement(representsCatalogElement);
    }

    @JsonIgnore
    public void setPendingRepresentedElementChange(ItemElement oldRepresentedElement) {
        pendingRepresentedElementChange = new MachineRepresentedElementChange(oldRepresentedElement);
    }

    @JsonIgnore
    public void setPendingRepresentedElementChange(ItemElement oldRepresentedElement,
            ItemDomainMachineDesign sourceTemplate) {
        pendingRepresentedElementChange = new MachineRepresentedElementChange(
                oldRepresentedElement, sourceTemplate);
    }

    @JsonIgnore
    public MachineRepresentedElementChange getPendingRepresentedElementChange() {
        return pendingRepresentedElementChange;
    }

    @JsonIgnore
    public void setPendingTrashChange(MachineTrashChange pendingTrashChange) {
        this.pendingTrashChange = pendingTrashChange;
    }

    @JsonIgnore
    public MachineTrashChange getPendingTrashChange() { return pendingTrashChange; }

    @JsonIgnore
    public void setPendingMachineAddChanges(List<MachineAddChange> changes) {
        pendingMachineAddChanges = changes == null ? null : new ArrayList<>(changes);
    }

    @JsonIgnore
    public List<MachineAddChange> getPendingMachineAddChanges() {
        return pendingMachineAddChanges == null
                ? new ArrayList<>() : new ArrayList<>(pendingMachineAddChanges);
    }

    public boolean isIsHoused() {
        ItemElement selfElement = getSelfElement();
        return selfElement.getIsHoused();
    }

    public void setIsHoused(boolean isHoused) {
        ItemElement selfElement = getSelfElement();
        selfElement.setIsHoused(isHoused);
    }

    @Override
    public SearchResult createSearchResultInfo(Pattern searchPattern) {
        SearchResult result = super.createSearchResultInfo(searchPattern);

        Item assignedItem = getAssignedItem();
        if (assignedItem != null) {
            String assignedItemName = assignedItem.getName();
            result.doesValueContainPattern("Assigned Item Name", assignedItemName, searchPattern);
        }

        return result;
    }

    @Override
    public String getStatusPropertyTypeName() {
        return MD_INTERNAL_STATUS_PROPERTY_TYPE;
    }

    public String getMoveToTrashErrorMsg() {
        return moveToTrashErrorMsg;
    }

    public void setMoveToTrashErrorMsg(String moveToTrashErrorMsg) {
        this.moveToTrashErrorMsg = moveToTrashErrorMsg;
    }

    public String getMoveToTrashWarningMsg() {
        return moveToTrashWarningMsg;
    }

    public void setMoveToTrashWarningMsg(String moveToTrashWarningMsg) {
        this.moveToTrashWarningMsg = moveToTrashWarningMsg;
    }

    public String getMoveToTrashRowStyle() {
        if (moveToTrashErrorMsg != null && !moveToTrashErrorMsg.isBlank()) {
            return "invalidTableData";
        } else if (moveToTrashWarningMsg != null && !moveToTrashWarningMsg.isBlank()) {
            return "warningTableData";
        } else {
            return null;
        }
    }

    @Override
    public Object getItemMetadataObject() {
        return getIocInfo(); 
    }

    public ItemMetadataIOC getIocInfo() {
        if (iocInfo == null && isItemIOC(this)) {
            iocInfo = new ItemMetadataIOC(this); 
        }
        return iocInfo;
    }

    @JsonIgnore
    public List<MachineDesignControlRelationshipListObject> getControlRelationshipList() {        
        return controlRelationshipList;
    }

    public void setControlRelationshipList(List<MachineDesignControlRelationshipListObject> controlRelationshipList) {
        this.controlRelationshipList = controlRelationshipList;
    }

    @JsonIgnore
    public List<ItemElement> getElementsToCreate() {
        if (elementsToCreate == null) {
            elementsToCreate = new ArrayList<>();
        }
        return elementsToCreate;
    }
    
    public void addElementToCreate(ItemElement element) {
        this.getElementsToCreate().add(element);
    }

    public void clearElementsToCreate() {
        if (elementsToCreate != null) {
            elementsToCreate.clear();
        }
    }

    @JsonIgnore
    public List<ItemDomainMachineDesign> getItemsToUpdate() {
        if (itemsToUpdate == null) {
            itemsToUpdate = new ArrayList<>();
        }
        return itemsToUpdate;
    }
    
    public void addItemToUpdate(ItemDomainMachineDesign item) {
        this.getItemsToUpdate().add(item);
    }

    public void clearItemsToUpdate() {
        if (itemsToUpdate != null) {
            itemsToUpdate.clear();
        }
    }

    @Override
    public boolean equals(Object object) {
        boolean equals = super.equals(object);                
        
        if (equals) {
            ItemDomainMachineDesign other = (ItemDomainMachineDesign) object; 
            equals = Objects.equals(this.getParentRelationshipId(), other.getParentRelationshipId());
        }
        
        return equals;
    }

    // <editor-fold defaultstate="collapsed" desc="Import functionality">
    
    @JsonIgnore
    public Float getImportSortOrder() {
        if ((importSortOrder == null) && (getId() != null)) {
            return getExportSortOrder();
        }
        return importSortOrder;
    }

    public void setImportSortOrder(Float importSortOrder) {

        this.importSortOrder = importSortOrder;

        // update sort order if item already exists, we set sort order in setImportChildParentRelationship() for new items
        if (this.getId() != null) {
            ItemDomainMachineDesign parentItem = getParentMachineDesign();
            if (parentItem == null) {
                return;
            }
            for (ItemElement parentRelElement : parentItem.getItemElementDisplayList()) {
                if (parentRelElement.getContainedItem1Id().equals(this.getId())) {
                    parentRelElement.setSortOrder(importSortOrder);
                    return;
                }
            }
        }
    }

    @JsonIgnore
    public Float getExportSortOrder() {
        ItemDomainMachineDesign parentItem = getParentMachineDesign();
        if (parentItem == null) {
            return null;
        }
        for (ItemElement parentRelElement : parentItem.getItemElementDisplayList()) {
            if (parentRelElement.getContainedItem1Id().equals(this.getId())) {
                return parentRelElement.getSortOrder();
            }
        }
        return null;
    }
    
    @JsonIgnore
    public ItemDomainCatalog getCatalogItem() {
        Item assignedItem = getAssignedItem();
        ItemDomainCatalog catalogItem = null;
        if (assignedItem instanceof ItemDomainInventory) {
            catalogItem = ((ItemDomainInventory) assignedItem).getCatalogItem();
        } else if (assignedItem instanceof ItemDomainCatalog) {
            catalogItem = (ItemDomainCatalog) assignedItem;
        }
        return catalogItem;
    }

    @JsonIgnore
    public String getCatalogItemName() {
        ItemDomainCatalog catalogItem = getCatalogItem();
        if (catalogItem != null) {
            return catalogItem.getName();
        } else {
            return null;
        }
    }

    @JsonIgnore
    public Map<String, String> getCatalogItemAttributeMap() throws CdbException {
        ItemDomainCatalog catalogItem = getCatalogItem();
        if (catalogItem != null) {
            return catalogItem.getAttributeMap();
        } else {
            return null;
        }
    }
    
    public void setImportAssemblyPart(String assemblyPart) {
        importAssemblyPart = assemblyPart;
    }
    
    @JsonIgnore
    public String getImportAssemblyPart() {
        if (importAssemblyPart == null) {
            ItemElement representsElement = getAssignedRepresentedElement();
            if (representsElement != null) {
                importAssemblyPart = representsElement.getName(); 
            }
        }
        return importAssemblyPart;
    }

    @JsonIgnore
    public String getImportTemplateAndParameters() {
        return importTemplateAndParameters;
    }

    public void setImportTemplateAndParameters(String importTemplateAndParameters) {
        this.importTemplateAndParameters = importTemplateAndParameters;
    }

    /**
     * Establishes parent/child relationship, with this item as child of
     * specified parentItem.
     *
     * @param childItem
     */
    public void setImportChildParentRelationship(
            ItemDomainMachineDesign parentItem,
            Float sortOrder) {

        if (parentItem != null) {
            // create ItemElement for new relationship
            ItemElement itemElement = importCreateItemElementForParent(parentItem, null, null, sortOrder);
            setImportChildParentRelationship(this, parentItem, itemElement);
        }
    }

    private static void setImportChildParentRelationship(
            ItemDomainMachineDesign childItem,
            ItemDomainMachineDesign parentItem,
            ItemElement itemElement) {

        itemElement.setImportChildItem(childItem);
    }

    private static ItemElement importCreateItemElementForParent(
            ItemDomainMachineDesign parentItem,
            UserInfo user,
            UserGroup group,
            Float sortOrder) {

        ItemElement itemElement = new ItemElement();

        ItemDomainMachineDesignBaseControllerUtility controllerUtility;
        controllerUtility = parentItem.getItemControllerUtility();

        String elementName
                = controllerUtility.generateUniqueElementNameForItem(parentItem);
        itemElement.setName(elementName);

        itemElement.setImportParentItem(parentItem, sortOrder, user, group);

        return itemElement;
    }

    public static ItemDomainMachineDesign importInstantiateTemplateUnderParent(
            ItemDomainMachineDesign templateItem,
            List<KeyValueObject> nameVars,
            ItemDomainMachineDesign parentItem,
            UserInfo user,
            UserGroup group) {

        String logMethodName = "instantiateTemplateUnderParent() ";

        if (templateItem == null || parentItem == null) {
            LOGGER.error(logMethodName + "must specify both template and parent items");
            return null;
        }

        ItemElement itemElement = importCreateItemElementForParent(parentItem, user, group, null);

        ItemDomainMachineDesignBaseControllerUtility utility = parentItem.getItemControllerUtility();

        ItemDomainMachineDesign newItem;
        try {         
            newItem = utility.createMachineDesignFromTemplateHierachically(
                    itemElement, templateItem, user, group, nameVars);
            setImportChildParentRelationship(newItem, parentItem, itemElement);
             
        } catch (CdbException | CloneNotSupportedException ex) {
            LOGGER.error(logMethodName + "failed to instantiate template "
                    + templateItem.getName() + ": " + ex.toString());
            return null;
        }

        return newItem;
    }

    @JsonIgnore
    public String getParentPath() {
        if (this.getParentMachineDesign() == null) {
            return "/";
        } else {
            return this.getParentMachineDesign().getParentPath()
                    + this.getParentMachineDesign().getName()
                    + "/";
        }
    }

// </editor-fold>
    // <editor-fold defaultstate="collapsed" desc="Controller variables for current.">        
    @JsonIgnore
    public List<ItemElementRelationship> getRelatedMAARCRelationshipsForCurrent() {
        return relatedMAARCRelationshipsForCurrent;
    }

    public void setRelatedMAARCRelationshipsForCurrent(List<ItemElementRelationship> relatedMAARCRelationshipsForCurrent) {
        this.relatedMAARCRelationshipsForCurrent = relatedMAARCRelationshipsForCurrent;
    }

    @JsonIgnore
    public EntityInfo getEntityInfoBranchUpdate() {
        return entityInfoBranchUpdate;
    }

    public void setEntityInfoBranchUpdate(EntityInfo entityInfoBranchUpdate) {
        this.entityInfoBranchUpdate = entityInfoBranchUpdate;
    }

    @JsonIgnore
    public List<MachineDesignConnectorListObject> getMdConnectorList() {
        return mdConnectorList;
    }

    public void setMdConnectorList(List<MachineDesignConnectorListObject> mdConnectorList) {
        this.mdConnectorList = mdConnectorList;
    }

    @JsonIgnore
    public ItemDomainMachineDesign getNewMdInventoryItem() {
        return newMdInventoryItem;
    }

    public void setNewMdInventoryItem(ItemDomainMachineDesign newMdInventoryItem) {
        this.newMdInventoryItem = newMdInventoryItem;
    }

    @JsonIgnore
    public String getMachineDesignName() {
        return machineDesignName;
    }

    public void setMachineDesignName(String machineDesignName) {
        this.machineDesignName = machineDesignName;
    }

    @JsonIgnore
    public List<KeyValueObject> getMachineDesignNameList() {
        return machineDesignNameList;
    }

    public void setMachineDesignNameList(List<KeyValueObject> list) {
        this.machineDesignNameList = list;
    }

    @JsonIgnore
    public Item getInventoryForElement() {
        return inventoryForElement;
    }

    public void setInventoryForElement(Item inventoryForElement) {
        this.inventoryForElement = inventoryForElement;
    }

    @JsonIgnore
    public boolean isInventoryIsInstalled() {
        return inventoryIsInstalled;
    }

    public void setInventoryIsInstalled(boolean inventoryIsInstalled) {
        this.inventoryIsInstalled = inventoryIsInstalled;
    }

    @JsonIgnore
    public String getQrIdForAssignedItem() {
        return qrIdForAssignedItem;
    }

    public void setQrIdForAssignedItem(String qrIdForAssignedItem) {
        this.qrIdForAssignedItem = qrIdForAssignedItem;
    }

    @JsonIgnore
    public Item getCatalogForElement() {
        return catalogForElement;
    }

    public void setCatalogForElement(Item catalogForElement) {
        this.catalogForElement = catalogForElement;
    }

    @JsonIgnore
    public Item getOriginalForElement() {
        return originalForElement;
    }

    public void setOriginalForElement(Item originalForElement) {
        this.originalForElement = originalForElement;
    }

    @JsonIgnore
    public boolean isDisplayCreateMachineDesignFromTemplateContent() {
        return displayCreateMachineDesignFromTemplateContent;
    }

    @JsonIgnore
    public DataModel getInstalledInventorySelectionForCurrentElement() {
        return installedInventorySelectionForCurrentElement;
    }

    public void setInstalledInventorySelectionForCurrentElement(DataModel installedInventorySelectionForCurrentElement) {
        this.installedInventorySelectionForCurrentElement = installedInventorySelectionForCurrentElement;
    }

    @JsonIgnore
    public DataModel getMachineDesignTemplatesSelectionList() {
        return machineDesignTemplatesSelectionList;
    }

    public void setMachineDesignTemplatesSelectionList(DataModel machineDesignTemplatesSelectionList) {
        this.machineDesignTemplatesSelectionList = machineDesignTemplatesSelectionList;
    }

    @JsonIgnore
    public DataModel getTopLevelMachineDesignSelectionList() {
        return topLevelMachineDesignSelectionList;
    }

    public void setTopLevelMachineDesignSelectionList(DataModel topLevelMachineDesignSelectionList) {
        this.topLevelMachineDesignSelectionList = topLevelMachineDesignSelectionList;
    }

    @JsonIgnore
    public List<ItemDomainMachineDesign> getMachineElementsRelatedToThis() {
        return machineElementsRelatedToThis;
    }

    public void setMachineElementsRelatedToThis(List<ItemDomainMachineDesign> machineElementsRelatedToThis) {
        this.machineElementsRelatedToThis = machineElementsRelatedToThis;
    }

    // </editor-fold>
}
