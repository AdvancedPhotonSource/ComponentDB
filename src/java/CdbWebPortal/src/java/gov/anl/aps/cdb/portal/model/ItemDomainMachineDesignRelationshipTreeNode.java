/*
 * Copyright (c) UChicago Argonne, LLC. All rights reserved.
 * See LICENSE file.
 */
package gov.anl.aps.cdb.portal.model;

import gov.anl.aps.cdb.portal.constants.EntityTypeName;
import gov.anl.aps.cdb.portal.constants.ItemElementRelationshipTypeNames;
import gov.anl.aps.cdb.portal.model.ItemDomainMachineDesignRelationshipTreeNode.MachineTreeRelationshipConfiguration;
import gov.anl.aps.cdb.portal.model.db.beans.ItemDomainMachineDesignFacade;
import gov.anl.aps.cdb.portal.model.db.entities.Domain;
import gov.anl.aps.cdb.portal.model.db.entities.Item;
import gov.anl.aps.cdb.portal.model.db.entities.ItemDomainMachineDesign;
import gov.anl.aps.cdb.portal.model.db.entities.ItemElement;
import gov.anl.aps.cdb.portal.model.db.entities.ItemElementRelationship;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 *
 * @author Dariusz
 */
public class ItemDomainMachineDesignRelationshipTreeNode extends ItemDomainMachineDesignBaseTreeNode<MachineTreeRelationshipConfiguration> {   

    private static final Logger LOGGER = LogManager.getLogger(ItemDomainMachineDesignRelationshipTreeNode.class.getName());

    public ItemDomainMachineDesignRelationshipTreeNode() {
    }

    public ItemDomainMachineDesignRelationshipTreeNode(List<ItemDomainMachineDesign> items, Domain domain,
            ItemDomainMachineDesignFacade facade, ItemElementRelationshipTypeNames relationshipToLoad, EntityTypeName entity) {
        this(items, domain, facade, relationshipToLoad, entity, false);
    }

    public ItemDomainMachineDesignRelationshipTreeNode(List<ItemDomainMachineDesign> items, Domain domain,
            ItemDomainMachineDesignFacade facade, ItemElementRelationshipTypeNames relationshipToLoad, EntityTypeName entity,
            boolean scopeByTree) {
        MachineTreeRelationshipConfiguration config = new MachineTreeRelationshipConfiguration(relationshipToLoad, entity);
        config.setScopeByTree(scopeByTree);
        initFirstLevel(items, domain, facade, config);
    }

    public ItemDomainMachineDesignRelationshipTreeNode(ItemDomainMachineDesign item, Domain domain,
            ItemDomainMachineDesignFacade facade, 
            ItemElementRelationshipTypeNames relationshipToLoad, EntityTypeName entity,
            boolean setTypes, boolean loadAllChildren) {
        this(item, domain, facade, relationshipToLoad, entity, setTypes, loadAllChildren, null);
    }

    /**
     * @param fixedTreeLinkElement when not null, all relationships are loaded for
     * this generic relationship tree (used when the tree is not rooted at the top-level node).
     */
    public ItemDomainMachineDesignRelationshipTreeNode(ItemDomainMachineDesign item, Domain domain,
            ItemDomainMachineDesignFacade facade, 
            ItemElementRelationshipTypeNames relationshipToLoad, EntityTypeName entity,
            boolean setTypes, boolean loadAllChildren, ItemElement fixedTreeLinkElement) {
        List<ItemDomainMachineDesign> items = new ArrayList<>();
        items.add(item);
        MachineTreeRelationshipConfiguration config = new MachineTreeRelationshipConfiguration(relationshipToLoad, entity);
        config.setScopeByTree(fixedTreeLinkElement != null);
        config.setFixedTreeLinkElement(fixedTreeLinkElement);
        config.setLoadAllChildren(loadAllChildren);
        config.setSetMachineTreeNodeType(setTypes);
        initFirstLevel(items, domain, facade, config);
    }   

    protected ItemDomainMachineDesignRelationshipTreeNode(ItemElement element, MachineTreeRelationshipConfiguration config, ItemDomainMachineDesignRelationshipTreeNode parent, boolean setType) {
        super(element, config, parent, setType);        
    }

    @Override
    protected ItemDomainMachineDesignRelationshipTreeNode createTreeNodeObject(ItemElement itemElement) {
        return new ItemDomainMachineDesignRelationshipTreeNode(itemElement, config, this, true);
    }
        
    @Override
    protected ItemDomainMachineDesignRelationshipTreeNode createTreeNodeObject(ItemElement element, MachineTreeRelationshipConfiguration config, ItemDomainMachineDesignBaseTreeNode parent, boolean setType) {
        return new ItemDomainMachineDesignRelationshipTreeNode(element, config, this, setType); 
    } 

    @Override
    protected <T extends ItemDomainMachineDesignBaseTreeNode> T createSearchResultChildNode(ItemDomainMachineDesignBaseTreeNode parentNode, ItemElement ie, boolean childrenLoaded) {
        Item item = ie.getContainedItem();
        EntityTypeName defaultEntityTypeName = config.getDefaultEntityTypeName();
        if (ItemDomainMachineDesign.isItemEntityType(item, defaultEntityTypeName.getValue())) {
            return super.createSearchResultChildNode(parentNode, ie, childrenLoaded); 
        }
        
        ItemDomainMachineDesignBaseTreeNode newNode = parentNode.createChildNode(ie, childrenLoaded, false);
        String type = MachineTreeRelationshipConfiguration.RELATIONSHIP_CHILD_NODE_TYPE;
        newNode.setType(type);
        return (T) newNode;         
    } 

    /**
     * Self element of the top-level node of the generic relationship tree this
     * node belongs to; null when the tree is not scoped by tree.
     */
    public ItemElement getTreeLinkElement() {
        if (!config.isScopeByTree()) {
            return null;
        }
        if (config.getFixedTreeLinkElement() != null) {
            return config.getFixedTreeLinkElement();
        }
        ItemDomainMachineDesignBaseTreeNode node = this;
        while (node.getParent() != null && !node.getIsTopLevel()) {
            node = node.getParent();
        }
        if (node.getParent() == null || node.getElement() == null) {
            // Invisible root node.
            return null;
        }
        Item rootItem = node.getElement().getContainedItem();
        return rootItem != null ? rootItem.getSelfElement() : null;
    }

    @Override
    protected Integer getTreeLinkElementId() {
        ItemElement treeLinkElement = getTreeLinkElement();
        return treeLinkElement != null ? treeLinkElement.getId() : null;
    }

    @Override
    protected List<ItemDomainMachineDesign> getParentItems(ItemDomainMachineDesign item) {        
        if (config.isScopeByTree()) {
            return getTreeScopedParentItems(item);
        }
        ItemDomainMachineDesignFacade designFacade = config.getFacade();
        ItemElementRelationshipTypeNames relationshipToLoad = config.getRelationshipToLoad();
                       
        Integer currentItemId = item.getId();
        Integer parentRelationshipId = item.getParentRelationshipId();
        
        List<ItemDomainMachineDesign> relationshiParentItems = designFacade.fetchRelationshipParentItems(currentItemId, relationshipToLoad.getDbId(), parentRelationshipId);                
        
        return relationshiParentItems; 
    }

    /**
     * Parents used while building filter results. Each returned parent is a clone
     * carrying the id of the relationship it was reached by, so the next level up
     * stays in the same tree.
     */
    private List<ItemDomainMachineDesign> getTreeScopedParentItems(ItemDomainMachineDesign item) {
        List<ItemDomainMachineDesign> parents = new ArrayList<>();
        EntityTypeName defaultEntityTypeName = config.getDefaultEntityTypeName();
        if (ItemDomainMachineDesign.isItemEntityType(item, defaultEntityTypeName.getValue())) {
            // Root nodes and their element children follow the element hierarchy.
            ItemDomainMachineDesign parentMachineDesign = item.getParentMachineDesign();
            if (parentMachineDesign != null) {
                parents.add(parentMachineDesign);
            }
            return parents;
        }

        ItemElement treeLinkElement = config.getFixedTreeLinkElement();
        Integer reachedByRelationshipId = item.getParentRelationshipId();
        if (treeLinkElement == null && reachedByRelationshipId != null) {
            for (ItemElementRelationship ier : item.getItemElementRelationshipList1()) {
                if (Objects.equals(ier.getId(), reachedByRelationshipId)) {
                    treeLinkElement = ier.getLinkItemElement();
                    break;
                }
            }
        }

        int relationshipTypeId = config.getRelationshipToLoad().getDbId();
        for (ItemElementRelationship ier : item.getRelationshipParentRelationships(relationshipTypeId, treeLinkElement)) {
            Item secondItem = ier.getSecondItem();
            if (!(secondItem instanceof ItemDomainMachineDesign)) {
                continue;
            }
            try {
                // Clone so the shared entity's transient parent relationship id is not altered.
                ItemDomainMachineDesign parent = (ItemDomainMachineDesign) secondItem.internalClone();
                parent.setParentRelationshipId(ier.getId());
                parents.add(parent);
            } catch (CloneNotSupportedException ex) {
                LOGGER.error(ex);
            }
        }
        return parents;
    }

    @Override
    protected ItemElement getParentItemElement(ItemDomainMachineDesign item) {
        EntityTypeName defaultEntityTypeName = config.getDefaultEntityTypeName();
        if (ItemDomainMachineDesign.isItemEntityType(item, defaultEntityTypeName.getValue())) {
            return super.getParentItemElement(item);             
        } 
        
        return createMockItemElement(item);
    }

    @Override
    protected List<ItemDomainMachineDesign> fetchMachineItemsByNameFilter(String nameFilter) {
        ItemDomainMachineDesignFacade designFacade = config.getFacade();
        int relationshipId = config.getRelationshipToLoad().getDbId();
        int entityTypeId = config.defaultEntityTypeName.getDbId();
        return designFacade.fetchNameFilterForRelationshipHierarchy(domain.getId(), entityTypeId, relationshipId, nameFilter); 
    }

    @Override
    protected void loadAdditionalChildren() {        
        ItemElementRelationshipTypeNames relationshipToLoad = getConfig().getRelationshipToLoad();
        String type = MachineTreeRelationshipConfiguration.RELATIONSHIP_CHILD_NODE_TYPE;
        loadRelationshipsFromRelationshipList(false, relationshipToLoad, type);
    }
    
    @Override
    protected boolean isLoadElementChildren() {
        ItemElement element = this.getElement();
        Item containedItem = element.getContainedItem();
        if (containedItem instanceof ItemDomainMachineDesign) {
            return ItemDomainMachineDesign.isItemEntityType(containedItem, config.getDefaultEntityTypeName().getValue());
        }

        return true;
    }

    @Override
    public MachineTreeRelationshipConfiguration createTreeNodeConfiguration() {
        return new MachineTreeRelationshipConfiguration(); 
    }   
    
    public class MachineTreeRelationshipConfiguration extends MachineTreeBaseConfiguration {
        
        public static final String RELATIONSHIP_CHILD_NODE_TYPE = "machineDesignRelationshipNode"; 
        
        ItemElementRelationshipTypeNames relationshipToLoad;
        EntityTypeName defaultEntityTypeName; 
        boolean scopeByTree = false;
        ItemElement fixedTreeLinkElement = null;

        public MachineTreeRelationshipConfiguration() {
        }       

        public MachineTreeRelationshipConfiguration(ItemElementRelationshipTypeNames relationshipToLoad, EntityTypeName defaultEntityTypeName) {
            this.relationshipToLoad = relationshipToLoad;
            this.defaultEntityTypeName = defaultEntityTypeName;
        }

        public ItemElementRelationshipTypeNames getRelationshipToLoad() {
            return relationshipToLoad;
        }

        public EntityTypeName getDefaultEntityTypeName() {
            return defaultEntityTypeName;
        }

        public boolean isScopeByTree() {
            return scopeByTree;
        }

        public void setScopeByTree(boolean scopeByTree) {
            this.scopeByTree = scopeByTree;
        }

        public ItemElement getFixedTreeLinkElement() {
            return fixedTreeLinkElement;
        }

        public void setFixedTreeLinkElement(ItemElement fixedTreeLinkElement) {
            this.fixedTreeLinkElement = fixedTreeLinkElement;
        }
        
    }

}
