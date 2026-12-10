/*
 * Copyright (c) UChicago Argonne, LLC. All rights reserved.
 * See LICENSE file.
 */
package gov.anl.aps.cdb.portal.model.db.beans;

import gov.anl.aps.cdb.common.exceptions.CdbException;
import gov.anl.aps.cdb.portal.model.db.entities.ItemElementRelationship;
import gov.anl.aps.cdb.portal.utilities.SessionUtility;
import java.util.List;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.NonUniqueResultException;
import jakarta.persistence.PersistenceContext;

/**
 *
 * @author djarosz
 */
@Stateless
public class ItemElementRelationshipFacade extends CdbEntityFacade<ItemElementRelationship> {

    @PersistenceContext(unitName = "CdbWebPortalPU")
    private EntityManager em;

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public ItemElementRelationshipFacade() {
        super(ItemElementRelationship.class);
    }
    
    public List<ItemElementRelationship> findItemElementRelationshipsByTypeAndItemDomain(String domainName, String relationshipTypeName) {
        return (List<ItemElementRelationship>) em
                .createNamedQuery("ItemElementRelationship.findRelationshipsByTypeAndItemDomain")
                .setParameter("domainName", domainName)
                .setParameter("relationshipTypeName", relationshipTypeName)
                .getResultList(); 
    }
    
    public ItemElementRelationship findItemElementRelationshipByNameAndItemElementId(String relationshipTypeName, int itemElementId) throws CdbException {
        try{
            return (ItemElementRelationship) em
                    .createNamedQuery("ItemElementRelationship.findByRelationshipTypeNameAndFirstElementId")
                    .setParameter("relationshipTypeName", relationshipTypeName)
                    .setParameter("itemElementId", itemElementId)
                    .getSingleResult();
        } catch (NoResultException ex) {
            
        } catch (NonUniqueResultException ex) {
            throw new CdbException(ex); 
        }
        return null;
    }
    
    public List<ItemElementRelationship> findItemElementRelationshipListByNameAndItemElementId(String relationshipTypeName, int itemElementId) {
        try{
            return (List<ItemElementRelationship>) em
                    .createNamedQuery("ItemElementRelationship.findByRelationshipTypeNameAndFirstElementId")
                    .setParameter("relationshipTypeName", relationshipTypeName)
                    .setParameter("itemElementId", itemElementId)
                    .getResultList(); 
        } catch (NoResultException ex) {
            
        }
        return null;
    }
    
    /**
     * Relationships of a type whose second (parent) element is given, limited to
     * one generic relationship tree (null link element = untagged relationships).
     */
    public List<ItemElementRelationship> findByTypeAndSecondElementAndLinkElement(int relationshipTypeId, int secondItemElementId, Integer linkItemElementId) {
        return findByTypeAndElementAndLinkElement("ItemElementRelationship.findByTypeAndSecondElementAndLinkElement", relationshipTypeId, secondItemElementId, linkItemElementId);
    }

    /**
     * Relationships of a type whose first (child) element is given, limited to
     * one generic relationship tree (null link element = untagged relationships).
     */
    public List<ItemElementRelationship> findByTypeAndFirstElementAndLinkElement(int relationshipTypeId, int firstItemElementId, Integer linkItemElementId) {
        return findByTypeAndElementAndLinkElement("ItemElementRelationship.findByTypeAndFirstElementAndLinkElement", relationshipTypeId, firstItemElementId, linkItemElementId);
    }

    /**
     * Relationships that only apply under the given parent relationship
     * (relationship_id_for_parent).
     */
    public List<ItemElementRelationship> findByRelationshipForParentId(int relationshipForParentId) {
        return em.createNamedQuery("ItemElementRelationship.findByRelationshipForParentId", ItemElementRelationship.class)
                .setParameter("relationshipForParentId", relationshipForParentId)
                .getResultList();
    }

    private List<ItemElementRelationship> findByTypeAndElementAndLinkElement(String namedQuery, int relationshipTypeId, int itemElementId, Integer linkItemElementId) {
        return em.createNamedQuery(namedQuery, ItemElementRelationship.class)
                .setParameter("relationshipTypeId", relationshipTypeId)
                .setParameter("itemElementId", itemElementId)
                .setParameter("linkItemElementId", linkItemElementId)
                .getResultList();
    }

    // Single transaction so a partial update is not left behind.
    public void editList(List<ItemElementRelationship> relationships) {
        for (ItemElementRelationship relationship : relationships) {
            em.merge(relationship);
        }
    }

    public static ItemElementRelationshipFacade getInstance() {
        return (ItemElementRelationshipFacade) SessionUtility.findFacade(ItemElementRelationshipFacade.class.getSimpleName()); 
    }
    
}
