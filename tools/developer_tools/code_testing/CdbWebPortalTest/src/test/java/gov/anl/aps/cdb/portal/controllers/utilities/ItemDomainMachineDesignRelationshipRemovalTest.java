/*
 * Copyright (c) UChicago Argonne, LLC. All rights reserved.
 * See LICENSE file.
 */
package gov.anl.aps.cdb.portal.controllers.utilities;

import gov.anl.aps.cdb.portal.constants.ItemDomainName;
import gov.anl.aps.cdb.portal.constants.ItemElementRelationshipTypeNames;
import gov.anl.aps.cdb.portal.model.db.beans.ItemElementRelationshipFacade;
import gov.anl.aps.cdb.portal.model.db.entities.Domain;
import gov.anl.aps.cdb.portal.model.db.entities.ItemDomainMachineDesign;
import gov.anl.aps.cdb.portal.model.db.entities.ItemElement;
import gov.anl.aps.cdb.portal.model.db.entities.ItemElementRelationship;
import gov.anl.aps.cdb.portal.model.db.entities.RelationshipType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Acceptance criteria for "Remove relationship" in generic machine relationship
 * hierarchies (e.g. Beam Path):
 * - only relationships are removed, never machine elements;
 * - the selected child -> parent link is always removed;
 * - a node left without a parent in the hierarchy loses its child links (recursively);
 * - a node still shown under another parent in the hierarchy keeps its subtree;
 * - the same links in other hierarchies are untouched;
 * - links that only apply under a removed link (Control "links only to parent")
 *   are removed with it, before it;
 * - Control and Power (untagged links) follow the same rules.
 */
public class ItemDomainMachineDesignRelationshipRemovalTest {

    private static final ItemElementRelationshipTypeNames GENERIC = ItemElementRelationshipTypeNames.genericMachine;
    private static final ItemElementRelationshipTypeNames CONTROL = ItemElementRelationshipTypeNames.control;
    private static final ItemElementRelationshipTypeNames POWER = ItemElementRelationshipTypeNames.power;

    private InMemoryRelationshipFacade facade;
    private ItemDomainMachineDesignRelationshipBaseControllerUtility utility;
    private ItemDomainMachineDesignRelationshipBaseControllerUtility controlUtility;
    private ItemDomainMachineDesignRelationshipBaseControllerUtility powerUtility;

    private int nextId = 1;

    private ItemDomainMachineDesign beamPath;
    private ItemDomainMachineDesign vacuum;

    @Before
    public void setUp() {
        facade = new InMemoryRelationshipFacade();
        utility = new ItemDomainMachineDesignRelationshipControllerUtility() {
            @Override
            protected ItemElementRelationshipFacade getItemElementRelationshipFacade() {
                return facade;
            }
        };
        controlUtility = new ItemDomainMachineDesignControlControllerUtility() {
            @Override
            protected ItemElementRelationshipFacade getItemElementRelationshipFacade() {
                return facade;
            }
        };
        powerUtility = new ItemDomainMachineDesignPowerControllerUtility() {
            @Override
            protected ItemElementRelationshipFacade getItemElementRelationshipFacade() {
                return facade;
            }
        };
        beamPath = machine("Beam Path");
        vacuum = machine("Vacuum");
    }

    @Test
    public void removingLeafRemovesOnlyItsLink() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        ItemDomainMachineDesign c = machine("C");
        ItemElementRelationship aToRoot = link(a, beamPath, beamPath);
        ItemElementRelationship bToA = link(b, a, beamPath);
        ItemElementRelationship cToA = link(c, a, beamPath);

        List<ItemElementRelationship> removed = remove(c, a, beamPath);

        assertLinks(removed, cToA);
        assertRemaining(aToRoot, bToA);
    }

    @Test
    public void removingNodeWithoutOtherParentRemovesItsBranch() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        ItemDomainMachineDesign c = machine("C");
        ItemDomainMachineDesign d = machine("D");
        ItemElementRelationship aToRoot = link(a, beamPath, beamPath);
        ItemElementRelationship bToA = link(b, a, beamPath);
        ItemElementRelationship cToB = link(c, b, beamPath);
        ItemElementRelationship dToC = link(d, c, beamPath);

        List<ItemElementRelationship> removed = remove(b, a, beamPath);

        assertLinks(removed, bToA, cToB, dToC);
        assertRemaining(aToRoot);
    }

    @Test
    public void nodeStillUnderAnotherParentKeepsItsSubtree() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign x = machine("X");
        ItemDomainMachineDesign b = machine("B");
        ItemDomainMachineDesign c = machine("C");
        ItemElementRelationship aToRoot = link(a, beamPath, beamPath);
        ItemElementRelationship xToRoot = link(x, beamPath, beamPath);
        ItemElementRelationship bToA = link(b, a, beamPath);
        ItemElementRelationship bToX = link(b, x, beamPath);
        ItemElementRelationship cToB = link(c, b, beamPath);

        List<ItemElementRelationship> removed = remove(b, a, beamPath);

        assertLinks(removed, bToA);
        assertRemaining(aToRoot, xToRoot, bToX, cToB);
    }

    @Test
    public void sharedDescendantUnderAnotherParentKeepsItsSubtree() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign x = machine("X");
        ItemDomainMachineDesign b = machine("B");
        ItemDomainMachineDesign d = machine("D");
        ItemDomainMachineDesign e = machine("E");
        ItemElementRelationship aToRoot = link(a, beamPath, beamPath);
        ItemElementRelationship xToRoot = link(x, beamPath, beamPath);
        ItemElementRelationship bToA = link(b, a, beamPath);
        ItemElementRelationship dToB = link(d, b, beamPath);
        ItemElementRelationship dToX = link(d, x, beamPath);
        ItemElementRelationship eToD = link(e, d, beamPath);

        List<ItemElementRelationship> removed = remove(b, a, beamPath);

        assertLinks(removed, bToA, dToB);
        assertRemaining(aToRoot, xToRoot, dToX, eToD);
    }

    @Test
    public void descendantWhoseParentsAreAllRemovedLosesItsSubtree() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        ItemDomainMachineDesign c = machine("C");
        ItemDomainMachineDesign d = machine("D");
        ItemDomainMachineDesign e = machine("E");
        ItemElementRelationship aToRoot = link(a, beamPath, beamPath);
        ItemElementRelationship bToA = link(b, a, beamPath);
        ItemElementRelationship cToB = link(c, b, beamPath);
        ItemElementRelationship dToB = link(d, b, beamPath);
        // D also under C, which is removed with the same branch.
        ItemElementRelationship dToC = link(d, c, beamPath);
        ItemElementRelationship eToD = link(e, d, beamPath);

        List<ItemElementRelationship> removed = remove(b, a, beamPath);

        assertLinks(removed, bToA, cToB, dToB, dToC, eToD);
        assertRemaining(aToRoot);
    }

    @Test
    public void sameLinksInOtherHierarchyAreUntouched() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        ItemDomainMachineDesign c = machine("C");
        ItemElementRelationship aToBeamPath = link(a, beamPath, beamPath);
        ItemElementRelationship bToABeamPath = link(b, a, beamPath);
        ItemElementRelationship cToBBeamPath = link(c, b, beamPath);
        ItemElementRelationship aToVacuum = link(a, vacuum, vacuum);
        ItemElementRelationship bToAVacuum = link(b, a, vacuum);
        ItemElementRelationship cToBVacuum = link(c, b, vacuum);

        List<ItemElementRelationship> removed = remove(b, a, beamPath);

        assertLinks(removed, bToABeamPath, cToBBeamPath);
        assertRemaining(aToBeamPath, aToVacuum, bToAVacuum, cToBVacuum);
    }

    @Test
    public void linkTheNodeWasLoadedByIsPreferred() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        ItemElementRelationship aToRoot = link(a, beamPath, beamPath);
        ItemElementRelationship bToA = link(b, a, beamPath);
        ItemElementRelationship bToRoot = link(b, beamPath, beamPath);

        // Parent given as A, but the tree node was loaded by the B -> root link.
        List<ItemElementRelationship> toRemove = utility.getTreeRelationshipsToRemove(b, a, bToRoot.getId(), beamPath.getSelfElement());

        assertLinks(toRemove, bToRoot);
        assertTrue(facade.rows.contains(bToA));
        assertTrue(facade.rows.contains(aToRoot));
    }

    @Test
    public void missingLinkRemovesNothing() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        ItemElementRelationship aToRoot = link(a, beamPath, beamPath);
        // B -> A exists only in another hierarchy.
        ItemElementRelationship bToAVacuum = link(b, a, vacuum);

        List<ItemElementRelationship> toRemove = utility.getTreeRelationshipsToRemove(b, a, null, beamPath.getSelfElement());

        assertTrue(toRemove.isEmpty());
        assertRemaining(aToRoot, bToAVacuum);
    }

    @Test
    public void removedLinksAreDroppedFromInMemoryItems() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        link(a, beamPath, beamPath);
        ItemElementRelationship bToA = link(b, a, beamPath);

        remove(b, a, beamPath);

        // A later merge of either item must not restore the link.
        assertFalse(b.getItemElementRelationshipList().contains(bToA));
        assertFalse(a.getItemElementRelationshipList1().contains(bToA));
    }

    @Test
    public void machineElementsAreNeverRemoved() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        link(a, beamPath, beamPath);
        link(b, a, beamPath);

        List<ItemElementRelationship> removed = remove(b, a, beamPath);

        // Only relationship rows are passed to the facade for removal.
        for (ItemElementRelationship ier : removed) {
            assertNotNull(ier.getFirstItemElement());
            assertNotNull(ier.getSecondItemElement());
        }
        assertEquals(describe(removed), describe(facade.removed));
    }

    @Test
    public void controlKeepsSubtreeOfNodeWithAnotherParent() {
        ItemDomainMachineDesign ioc = machine("IOC");
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign x = machine("X");
        ItemDomainMachineDesign b = machine("B");
        ItemDomainMachineDesign c = machine("C");
        ItemElementRelationship aToIoc = link(CONTROL, a, ioc, null, null);
        ItemElementRelationship xToIoc = link(CONTROL, x, ioc, null, null);
        ItemElementRelationship bToA = link(CONTROL, b, a, null, null);
        ItemElementRelationship bToX = link(CONTROL, b, x, null, null);
        ItemElementRelationship cToB = link(CONTROL, c, b, null, null);

        List<ItemElementRelationship> removed = remove(controlUtility, b, a, null);

        assertLinks(removed, bToA);
        assertRemaining(aToIoc, xToIoc, bToX, cToB);
    }

    @Test
    public void controlRemovesBranchOfNodeWithoutOtherParent() {
        ItemDomainMachineDesign ioc = machine("IOC");
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        ItemDomainMachineDesign c = machine("C");
        ItemElementRelationship aToIoc = link(CONTROL, a, ioc, null, null);
        ItemElementRelationship bToA = link(CONTROL, b, a, null, null);
        ItemElementRelationship cToB = link(CONTROL, c, b, null, null);

        List<ItemElementRelationship> removed = remove(controlUtility, b, a, null);

        assertLinks(removed, bToA, cToB);
        assertRemaining(aToIoc);
    }

    @Test
    public void linksOnlyUnderRemovedParentLinkAreRemoved() {
        ItemDomainMachineDesign ioc = machine("IOC");
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign x = machine("X");
        ItemDomainMachineDesign b = machine("B");
        ItemDomainMachineDesign c = machine("C");
        ItemDomainMachineDesign d = machine("D");
        ItemDomainMachineDesign e = machine("E");
        ItemElementRelationship aToIoc = link(CONTROL, a, ioc, null, null);
        ItemElementRelationship xToIoc = link(CONTROL, x, ioc, null, null);
        ItemElementRelationship bToA = link(CONTROL, b, a, null, null);
        ItemElementRelationship bToX = link(CONTROL, b, x, null, null);
        // C is linked to B only under the B -> A link; D to B under any parent.
        ItemElementRelationship cToBUnderA = link(CONTROL, c, b, null, bToA);
        ItemElementRelationship eToC = link(CONTROL, e, c, null, null);
        ItemElementRelationship dToB = link(CONTROL, d, b, null, null);

        List<ItemElementRelationship> removed = remove(controlUtility, b, a, null);

        assertLinks(removed, bToA, cToBUnderA, eToC);
        assertRemaining(aToIoc, xToIoc, bToX, dToB);
    }

    @Test
    public void dependentLinksAreRemovedBeforeTheirParentLink() {
        ItemDomainMachineDesign ioc = machine("IOC");
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        link(CONTROL, a, ioc, null, null);
        ItemElementRelationship bToA = link(CONTROL, b, a, null, null);
        ItemElementRelationship cToBUnderA = link(CONTROL, machine("C"), b, null, bToA);

        remove(controlUtility, b, a, null);

        // relationship_id_for_parent references the parent link.
        assertTrue(facade.removed.indexOf(cToBUnderA) < facade.removed.indexOf(bToA));
    }

    @Test
    public void controlLinkTheNodeWasLoadedByIsPreferred() {
        ItemDomainMachineDesign ioc = machine("IOC");
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        ItemElementRelationship aToIoc = link(CONTROL, a, ioc, null, null);
        ItemElementRelationship bToA = link(CONTROL, b, a, null, null);
        ItemElementRelationship bToIoc = link(CONTROL, b, ioc, null, null);

        List<ItemElementRelationship> toRemove = controlUtility.getTreeRelationshipsToRemove(b, a, bToIoc.getId(), null);

        assertLinks(toRemove, bToIoc);
        assertTrue(facade.rows.contains(aToIoc));
        assertTrue(facade.rows.contains(bToA));
    }

    @Test
    public void relationshipTypesAreKeptApart() {
        ItemDomainMachineDesign a = machine("A");
        ItemDomainMachineDesign b = machine("B");
        ItemDomainMachineDesign c = machine("C");
        ItemElementRelationship bToAPower = link(POWER, b, a, null, null);
        ItemElementRelationship cToBPower = link(POWER, c, b, null, null);
        ItemElementRelationship bToAControl = link(CONTROL, b, a, null, null);
        ItemElementRelationship cToBControl = link(CONTROL, c, b, null, null);

        List<ItemElementRelationship> removed = remove(powerUtility, b, a, null);

        assertLinks(removed, bToAPower, cToBPower);
        assertRemaining(bToAControl, cToBControl);
    }

    private List<ItemElementRelationship> remove(ItemDomainMachineDesignRelationshipBaseControllerUtility removalUtility,
            ItemDomainMachineDesign child, ItemDomainMachineDesign parent, ItemDomainMachineDesign tree) {
        ItemElement treeLinkElement = tree != null ? tree.getSelfElement() : null;
        List<ItemElementRelationship> toRemove = removalUtility.getTreeRelationshipsToRemove(child, parent, null, treeLinkElement);
        removalUtility.removeTreeRelationships(toRemove, child, parent);
        return toRemove;
    }

    private List<ItemElementRelationship> remove(ItemDomainMachineDesign child, ItemDomainMachineDesign parent, ItemDomainMachineDesign tree) {
        return remove(utility, child, parent, tree);
    }

    private void assertLinks(List<ItemElementRelationship> actual, ItemElementRelationship... expected) {
        assertEquals(describe(Arrays.asList(expected)), describe(actual));
    }

    private void assertRemaining(ItemElementRelationship... expected) {
        assertEquals(describe(Arrays.asList(expected)), describe(facade.rows));
    }

    private static Set<String> describe(List<ItemElementRelationship> relationships) {
        return relationships.stream()
                .map(ier -> ier.getFirstItem().getName() + " -> " + ier.getSecondItem().getName()
                + " [" + (ier.getLinkItemElement() != null ? ier.getLinkItemElement().getParentItem().getName() : "untagged")
                + ", " + ier.getRelationshipType().getName() + "]")
                .collect(Collectors.toCollection(HashSet::new));
    }

    private ItemDomainMachineDesign machine(String name) {
        ItemDomainMachineDesign machine = new ItemDomainMachineDesign();
        machine.setId(nextId++);
        machine.setName(name);
        machine.setDomain(new Domain(ItemDomainName.MACHINE_DESIGN_ID, ItemDomainName.machineDesign.getValue()));
        machine.setEntityTypeListFromApi(new ArrayList<>());
        ItemElement self = new ItemElement();
        self.setId(nextId++);
        self.setParentItem(machine);
        self.setItemElementRelationshipList(new ArrayList<>());
        self.setItemElementRelationshipList1(new ArrayList<>());
        machine.setFullItemElementList(new ArrayList<>(Arrays.asList(self)));
        return machine;
    }

    // Generic child -> parent link tagged with the tree (top-level node) it belongs to.
    private ItemElementRelationship link(ItemDomainMachineDesign child, ItemDomainMachineDesign parent, ItemDomainMachineDesign tree) {
        return link(GENERIC, child, parent, tree, null);
    }

    /**
     * @param tree null for untagged (Control/Power) links.
     * @param relationshipForParent link this one only applies under, may be null.
     */
    private ItemElementRelationship link(ItemElementRelationshipTypeNames type, ItemDomainMachineDesign child, ItemDomainMachineDesign parent,
            ItemDomainMachineDesign tree, ItemElementRelationship relationshipForParent) {
        ItemElementRelationship ier = new ItemElementRelationship();
        ier.setId(nextId++);
        ier.setRelationshipType(new RelationshipType(type.getDbId(), type.getValue()));
        ier.setFirstItemElement(child.getSelfElement());
        ier.setSecondItemElement(parent.getSelfElement());
        ier.setLinkItemElement(tree != null ? tree.getSelfElement() : null);
        ier.setRelationshipForParent(relationshipForParent);
        child.getItemElementRelationshipList().add(ier);
        parent.getItemElementRelationshipList1().add(ier);
        facade.rows.add(ier);
        return ier;
    }

    // Stands in for the db: same filters as the named queries.
    private static class InMemoryRelationshipFacade extends ItemElementRelationshipFacade {

        final List<ItemElementRelationship> rows = new ArrayList<>();
        List<ItemElementRelationship> removed = new ArrayList<>();

        @Override
        public List<ItemElementRelationship> findByTypeAndSecondElementAndLinkElement(int relationshipTypeId, int secondItemElementId, Integer linkItemElementId) {
            return rows.stream()
                    .filter(ier -> matches(ier, relationshipTypeId, linkItemElementId))
                    .filter(ier -> ier.getSecondItemElement().getId() == secondItemElementId)
                    .collect(Collectors.toList());
        }

        @Override
        public List<ItemElementRelationship> findByTypeAndFirstElementAndLinkElement(int relationshipTypeId, int firstItemElementId, Integer linkItemElementId) {
            return rows.stream()
                    .filter(ier -> matches(ier, relationshipTypeId, linkItemElementId))
                    .filter(ier -> ier.getFirstItemElement().getId() == firstItemElementId)
                    .collect(Collectors.toList());
        }

        @Override
        public List<ItemElementRelationship> findByRelationshipForParentId(int relationshipForParentId) {
            return rows.stream()
                    .filter(ier -> ier.getRelationshipForParent() != null && ier.getRelationshipForParent().getId() == relationshipForParentId)
                    .collect(Collectors.toList());
        }

        @Override
        public void remove(List<ItemElementRelationship> entities, ItemElementRelationship updateEntity) {
            removed = new ArrayList<>(entities);
            rows.removeAll(entities);
        }

        private static boolean matches(ItemElementRelationship ier, int relationshipTypeId, Integer linkItemElementId) {
            Integer linkId = ier.getLinkItemElement() != null ? ier.getLinkItemElement().getId() : null;
            return ier.getRelationshipType().getId() == relationshipTypeId
                    && Objects.equals(linkId, linkItemElementId);
        }
    }
}
