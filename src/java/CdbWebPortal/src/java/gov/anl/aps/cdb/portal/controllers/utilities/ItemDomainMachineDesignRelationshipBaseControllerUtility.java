/*
 * Copyright (c) UChicago Argonne, LLC. All rights reserved.
 * See LICENSE file.
 */
package gov.anl.aps.cdb.portal.controllers.utilities;

import gov.anl.aps.cdb.common.exceptions.InvalidArgument;
import gov.anl.aps.cdb.common.exceptions.InvalidObjectState;
import gov.anl.aps.cdb.portal.constants.EntityTypeName;
import gov.anl.aps.cdb.portal.constants.ItemElementRelationshipTypeNames;
import gov.anl.aps.cdb.portal.model.db.beans.ItemElementRelationshipFacade;
import gov.anl.aps.cdb.portal.model.db.beans.RelationshipTypeFacade;
import gov.anl.aps.cdb.portal.model.db.entities.EntityType;
import gov.anl.aps.cdb.portal.model.db.entities.Item;
import gov.anl.aps.cdb.portal.model.db.entities.ItemDomainMachineDesign;
import gov.anl.aps.cdb.portal.model.db.entities.ItemElement;
import gov.anl.aps.cdb.portal.model.db.entities.ItemElementRelationship;
import gov.anl.aps.cdb.portal.model.db.entities.RelationshipType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;

/**
 *
 * @author darek
 */
public abstract class ItemDomainMachineDesignRelationshipBaseControllerUtility extends ItemDomainMachineDesignBaseControllerUtility {

    private RelationshipTypeFacade relationshipTypeFacade;
    private ItemElementRelationshipFacade itemElementRelationshipFacade;

    public abstract ItemElementRelationshipTypeNames getRelationshipTypeName();

    // Entity type marking the top-level (root) nodes of this relationship hierarchy.
    public abstract EntityTypeName getRelationshipMachineEntityTypeName();

    public ItemDomainMachineDesignRelationshipBaseControllerUtility() {
        relationshipTypeFacade = RelationshipTypeFacade.getInstance();
    }

    public ItemElementRelationship applyRelationship(ItemDomainMachineDesign relatedElement, ItemDomainMachineDesign relatingElement) throws InvalidArgument, InvalidObjectState {
        return applyRelationship(relatedElement, relatingElement, null);
    }

    public ItemElementRelationship applyRelationship(ItemDomainMachineDesign relatedElement, ItemDomainMachineDesign relatingElement, Integer linkedParentRelationshipId) throws InvalidArgument, InvalidObjectState {
        return applyRelationship(relatedElement, relatingElement, linkedParentRelationshipId, null);
    }

    /**
     * @param treeLinkElement self element of the top-level node of the tree the
     * relationship belongs to; required when {@link #isScopedByTree()}, otherwise null.
     */
    public ItemElementRelationship applyRelationship(ItemDomainMachineDesign relatedElement, ItemDomainMachineDesign relatingElement, Integer linkedParentRelationshipId, ItemElement treeLinkElement) throws InvalidArgument, InvalidObjectState {
        if (isScopedByTree() && treeLinkElement == null) {
            throw new InvalidArgument("Relationship hierarchy (top-level node) was not specified.");
        }
        if (!isScopedByTree()) {
            treeLinkElement = null;
        }
        Integer linkElementId = treeLinkElement != null ? treeLinkElement.getId() : null;

        // Verify the controlled node is not assigned to any entity type. Only standard machine design supported. 
        boolean failedControlledNodeTypeCheck = true;
        if (relatedElement instanceof ItemDomainMachineDesign) {
            List<EntityType> controlledEntityTypeList = relatedElement.getEntityTypeList();
            if (controlledEntityTypeList.isEmpty()) {
                failedControlledNodeTypeCheck = false;
            }
        }
        if (failedControlledNodeTypeCheck) {
            throw new InvalidArgument("Only standard machine designs with no entity type can be controlled.");
        }

        if (relatedElement.equals(relatingElement)) {
            throw new InvalidArgument("Machine cannot be related to itself.");
        }

        // Verify the controlling node is associated with the control hierarchy.
        ItemDomainMachineDesign controllingControlTypeItem = relatingElement;
        Integer parentItemId = relatingElement.getId();
        Integer proposedChildItemId = relatedElement.getId();
        ItemElementRelationshipTypeNames relationshipTypeName = getRelationshipTypeName();
        String relationshipName = relationshipTypeName.getValue();
        int relationshipId = relationshipTypeName.getDbId();

        while (controllingControlTypeItem != null) {
            if (ItemDomainMachineDesign.isItemEntityType(controllingControlTypeItem, getRelationshipMachineEntityTypeName().getValue())) {
                break;
            }

            Integer itemId = controllingControlTypeItem.getId();
            List<ItemDomainMachineDesign> controllingParents = itemFacade.fetchRelationshipParentItems(itemId, relationshipId, null, linkElementId);

            int controlParentsCount = controllingParents.size();
            if (isAllowMultipleRelationships()) {
                if (controlParentsCount > 0) {
                    controllingControlTypeItem = controllingParents.get(controlParentsCount - 1);
                    continue;
                }
            } else {
                if (controlParentsCount > 1) {
                    throw new InvalidArgument("Invalid data. Item is controlled by multiple items.");
                } else if (controlParentsCount == 1) {
                    controllingControlTypeItem = controllingParents.get(0);
                    continue;
                }
            }

            controllingControlTypeItem = null;
        }

        if (controllingControlTypeItem == null) {
            throw new InvalidArgument("Controlling element provided is not associated with the machine " + getRelationshipMachineEntityTypeName().getValue().toLowerCase() + " hierarchy.");
        }

        if (treeLinkElement != null) {
            // Root reached must belong to the requested tree.
            ItemDomainMachineDesign treeRoot = controllingControlTypeItem.getTopLevelMachineDesign();
            if (!Objects.equals(treeRoot.getSelfElement(), treeLinkElement)) {
                throw new InvalidArgument("Relating element is not part of the selected relationship hierarchy.");
            }
        }

        RelationshipType templateRelationship
                = relationshipTypeFacade.findByName(relationshipName);

        List<ItemDomainMachineDesign> machineItems = itemFacade.fetchRelationshipParentItems(relatedElement.getId(), relationshipId, null, linkElementId);

        switch (machineItems.size()) {
            case 0:
                // Perfect to proceed
                break;
            case 1:
                ItemDomainMachineDesign relatedItem = machineItems.get(0);
                String name = relatedItem.getName();

                verifyExistingRelationship(machineItems, relatingElement, relatedElement, linkedParentRelationshipId, relationshipId);

                if (isAllowMultipleRelationships()) {
                    verifyCircularRelationship(relationshipId, parentItemId, proposedChildItemId, linkElementId);
                    break;
                }
                throw new InvalidArgument("The item is already related by: " + name);
            default:
                verifyExistingRelationship(machineItems, relatingElement, relatedElement, linkedParentRelationshipId, relationshipId);
                // Verify if any of the existing relationship already exists.                 
                if (isAllowMultipleRelationships()) {
                    verifyCircularRelationship(relationshipId, parentItemId, proposedChildItemId, linkElementId);
                    break;
                }
                throw new InvalidArgument("The item already has relationship defined");
        }

        // Todo check if a relationship already exists.
        // Create item element relationship between the template and the clone 
        ItemElementRelationship itemElementRelationship = new ItemElementRelationship();
        itemElementRelationship.setRelationshipType(templateRelationship);
        itemElementRelationship.setFirstItemElement(relatedElement.getSelfElement());
        itemElementRelationship.setSecondItemElement(relatingElement.getSelfElement());
        itemElementRelationship.setLinkItemElement(treeLinkElement);
        if (treeLinkElement != null) {
            // Append as last child of the relating element within the tree.
            float maxSortOrder = 0;
            for (ItemElementRelationship sibling : getTreeChildRelationships(relatingElement, treeLinkElement)) {
                Float siblingSortOrder = sibling.getFirstSortOrder();
                if (siblingSortOrder != null && siblingSortOrder > maxSortOrder) {
                    maxSortOrder = siblingSortOrder;
                }
            }
            itemElementRelationship.setFirstSortOrder(maxSortOrder + 1);
        }

        relatedElement.getItemElementRelationshipList().add(itemElementRelationship);
        relatingElement.getItemElementRelationshipList1().add(itemElementRelationship);

        return itemElementRelationship;
    }

    private void verifyExistingRelationship(List<ItemDomainMachineDesign> machineItems, ItemDomainMachineDesign relatingElement, ItemDomainMachineDesign relatedElement, Integer linkedParentRelationshipId, Integer relationshipTypeId) throws InvalidArgument {        
        for (ItemDomainMachineDesign parentItem : machineItems) {
            String name = parentItem.getName();
            if (parentItem.equals(relatingElement)) {
                boolean failed = true; 
                if (linkedParentRelationshipId != null) {
                    List<ItemElementRelationship> itemElementRelationshipList = relatedElement.getItemElementRelationshipList();
                    failed = false; 
                    for (ItemElementRelationship ier : itemElementRelationshipList) {
                        if (Objects.equals(ier.getRelationshipType().getId(), relationshipTypeId)) {
                            ItemElementRelationship relationshipForParent = ier.getRelationshipForParent();
                            if (relationshipForParent == null) {
                                // Non-linked relationship to the item. 
                                Item secondItem = ier.getSecondItem();
                                if (secondItem.equals(relatingElement)) {
                                    failed = true; 
                                    break; 
                                }
                                continue; 
                            }                            
                            if (Objects.equals(relationshipForParent.getId(), linkedParentRelationshipId)) {
                                failed = true; 
                                break; 
                            }
                        }
                    }
                } 

                if (failed) {
                    throw new InvalidArgument("Relationship with " + name + " already exists");
                }
            }

        }
    }

    public void verifyCircularRelationship(Integer relationshipTypeId, Integer parentItemId, Integer proposedChildItemId) throws InvalidObjectState {
        verifyCircularRelationship(relationshipTypeId, parentItemId, proposedChildItemId, null);
    }

    public void verifyCircularRelationship(Integer relationshipTypeId, Integer parentItemId, Integer proposedChildItemId, Integer linkElementId) throws InvalidObjectState {
        List<Item> problemItems = itemFacade.isItemRelationshipHaveCircularReference(relationshipTypeId, parentItemId, proposedChildItemId, linkElementId);
        if (!problemItems.isEmpty()) {
            Item problemItem = problemItems.get(0);
            throw new InvalidObjectState("Entry has a circular reference problem. The item has relationship with " + problemItem + " is on the same relationship branch.");
        }
    }

    protected boolean isAllowMultipleRelationships() {
        return false;
    }

    /**
     * Relationships to the children of parent within one tree, in display order
     * (first_sort_order, unsorted last, then child name). Read from the db since
     * the parent's in-memory relationship list may be out of date.
     */
    public List<ItemElementRelationship> getTreeChildRelationships(ItemDomainMachineDesign parent, ItemElement treeLinkElement) {
        List<ItemElementRelationship> result = new ArrayList<>();
        ItemElement parentSelfElement = parent.getSelfElement();
        if (parentSelfElement == null || parentSelfElement.getId() == null) {
            return result;
        }
        int relationshipId = getRelationshipTypeName().getDbId();
        Integer linkElementId = treeLinkElement != null ? treeLinkElement.getId() : null;
        result.addAll(getItemElementRelationshipFacade().findByTypeAndSecondElementAndLinkElement(relationshipId, parentSelfElement.getId(), linkElementId));
        result.sort(Comparator
                .comparing(ItemElementRelationship::getFirstSortOrder, Comparator.nullsLast(Comparator.<Float>naturalOrder()))
                .thenComparing((ItemElementRelationship ier) -> ier.getFirstItem().getName(), Comparator.nullsLast(Comparator.<String>naturalOrder())));
        return result;
    }

    /**
     * Moves child one position up or down among its siblings in the tree and
     * renumbers and persists all siblings.
     */
    public void moveTreeChildRelationship(ItemDomainMachineDesign parent, ItemDomainMachineDesign child, ItemElement treeLinkElement, boolean moveUp) throws InvalidArgument {
        List<ItemElementRelationship> siblings = getTreeChildRelationships(parent, treeLinkElement);
        // Match by ids: ItemDomainMachineDesign.equals() also compares the transient parentRelationshipId.
        Integer childRelationshipId = child.getParentRelationshipId();
        int index = -1;
        for (int i = 0; i < siblings.size(); i++) {
            if (childRelationshipId != null && childRelationshipId.equals(siblings.get(i).getId())) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            for (int i = 0; i < siblings.size(); i++) {
                Item siblingChild = siblings.get(i).getFirstItem();
                if (siblingChild != null && Objects.equals(siblingChild.getId(), child.getId())) {
                    index = i;
                    break;
                }
            }
        }
        if (index < 0) {
            throw new InvalidArgument("Relationship of " + child + " to " + parent + " was not found.");
        }
        int newIndex = moveUp ? index - 1 : index + 1;
        if (newIndex < 0 || newIndex >= siblings.size()) {
            throw new InvalidArgument(child + " is already " + (moveUp ? "first." : "last."));
        }
        Collections.swap(siblings, index, newIndex);
        for (int i = 0; i < siblings.size(); i++) {
            siblings.get(i).setFirstSortOrder((float) (i + 1));
        }
        getItemElementRelationshipFacade().editList(siblings);

        // Sync in-memory copies so a later merge of parent does not restore old order.
        for (ItemElementRelationship ier : parent.getItemElementRelationshipList1()) {
            for (ItemElementRelationship sibling : siblings) {
                if (ier.getId() != null && ier.getId().equals(sibling.getId())) {
                    ier.setFirstSortOrder(sibling.getFirstSortOrder());
                    break;
                }
            }
        }
    }

    /**
     * Relationships to remove when the child -> parent link is removed from a
     * hierarchy: the link itself, links that only apply under a removed link
     * (relationship_id_for_parent) and, for every node left without a parent in
     * the hierarchy, its child links (recursively). Read from the db; ordered so
     * a link comes after every link it depends on.
     *
     * @param childParentRelationshipId id of the link the child was loaded by in
     * the tree (preferred match), may be null.
     */
    public List<ItemElementRelationship> getTreeRelationshipsToRemove(ItemDomainMachineDesign child, ItemDomainMachineDesign parent, Integer childParentRelationshipId, ItemElement treeLinkElement) {
        Map<Integer, ItemElementRelationship> toRemove = new LinkedHashMap<>();
        ItemElement childSelfElement = child.getSelfElement();
        ItemElement parentSelfElement = parent.getSelfElement();
        if (childSelfElement == null || parentSelfElement == null) {
            return new ArrayList<>();
        }
        int relationshipTypeId = getRelationshipTypeName().getDbId();
        Integer linkElementId = treeLinkElement != null ? treeLinkElement.getId() : null;
        ItemElementRelationshipFacade facade = getItemElementRelationshipFacade();

        ItemElementRelationship selected = null;
        for (ItemElementRelationship ier : facade.findByTypeAndFirstElementAndLinkElement(relationshipTypeId, childSelfElement.getId(), linkElementId)) {
            if (childParentRelationshipId != null && childParentRelationshipId.equals(ier.getId())) {
                selected = ier;
                break;
            }
            if (selected == null && Objects.equals(ier.getSecondItemElement().getId(), parentSelfElement.getId())) {
                selected = ier;
            }
        }
        if (selected == null) {
            return new ArrayList<>();
        }

        markForRemoval(selected, relationshipTypeId, linkElementId, toRemove);
        return new ArrayList<>(toRemove.values());
    }

    // Terminates as each link is marked once; the child is re-evaluated whenever one of its parent links is marked.
    private void markForRemoval(ItemElementRelationship ier, int relationshipTypeId, Integer linkElementId, Map<Integer, ItemElementRelationship> toRemove) {
        if (toRemove.containsKey(ier.getId())) {
            return;
        }
        toRemove.put(ier.getId(), ier);

        // Links that only apply under this link cannot outlive it.
        for (ItemElementRelationship dependent : getItemElementRelationshipFacade().findByRelationshipForParentId(ier.getId())) {
            markForRemoval(dependent, relationshipTypeId, linkElementId, toRemove);
        }

        collectOrphanedTreeRelationships(ier.getFirstItemElement().getId(), relationshipTypeId, linkElementId, toRemove);
    }

    private void collectOrphanedTreeRelationships(Integer elementId, int relationshipTypeId, Integer linkElementId, Map<Integer, ItemElementRelationship> toRemove) {
        ItemElementRelationshipFacade facade = getItemElementRelationshipFacade();
        for (ItemElementRelationship parentLink : facade.findByTypeAndFirstElementAndLinkElement(relationshipTypeId, elementId, linkElementId)) {
            if (!toRemove.containsKey(parentLink.getId())) {
                // Still shown under another parent in this hierarchy; keep its subtree.
                return;
            }
        }
        for (ItemElementRelationship childLink : facade.findByTypeAndSecondElementAndLinkElement(relationshipTypeId, elementId, linkElementId)) {
            markForRemoval(childLink, relationshipTypeId, linkElementId, toRemove);
        }
    }

    /**
     * Removes the relationships in one transaction and drops them from the given
     * items' in-memory lists so a later merge does not restore them.
     */
    public void removeTreeRelationships(List<ItemElementRelationship> relationships, ItemDomainMachineDesign... inMemoryItems) {
        // Dependent links (relationship_id_for_parent) are marked after their parent link; remove them first.
        List<ItemElementRelationship> removalOrder = new ArrayList<>(relationships);
        Collections.reverse(removalOrder);
        getItemElementRelationshipFacade().remove(removalOrder, null);

        Set<Integer> removedIds = new HashSet<>();
        for (ItemElementRelationship ier : relationships) {
            removedIds.add(ier.getId());
        }
        for (ItemDomainMachineDesign item : inMemoryItems) {
            if (item == null || item.getSelfElement() == null) {
                continue;
            }
            List<ItemElementRelationship> linksAsChild = item.getItemElementRelationshipList();
            List<ItemElementRelationship> linksAsParent = item.getItemElementRelationshipList1();
            if (linksAsChild != null) {
                linksAsChild.removeIf(ier -> ier.getId() != null && removedIds.contains(ier.getId()));
            }
            if (linksAsParent != null) {
                linksAsParent.removeIf(ier -> ier.getId() != null && removedIds.contains(ier.getId()));
            }
        }
    }

    // Overridable for tests.
    protected ItemElementRelationshipFacade getItemElementRelationshipFacade() {
        if (itemElementRelationshipFacade == null) {
            itemElementRelationshipFacade = ItemElementRelationshipFacade.getInstance();
        }
        return itemElementRelationshipFacade;
    }

    // True when relationships are tagged with (and scoped to) the top-level node of their tree.
    public boolean isScopedByTree() {
        return false;
    }

}
