/*
 * Copyright (c) UChicago Argonne, LLC. All rights reserved.
 * See LICENSE file.
 */
package gov.anl.aps.cdb.portal.view.objects;

import gov.anl.aps.cdb.portal.model.db.entities.ItemDomainLocation;
import java.io.Serializable;

/**
 * One suggestion of the drill-down location autocomplete.
 */
public class LocationPathOption implements Serializable {

    public enum Kind {
        LOCATION, USE_PARENT, CLEAR
    }

    public static final String PATH_SEPARATOR = " \u203A ";
    public static final String PATH_SEPARATOR_CHAR = "\u203A";

    private final ItemDomainLocation location;
    private final String value;
    private final String label;
    private final boolean hasChildren;
    private final Kind kind;

    public LocationPathOption(ItemDomainLocation location, String value, String label, boolean hasChildren, Kind kind) {
        this.location = location;
        this.value = value;
        this.label = label;
        this.hasChildren = hasChildren;
        this.kind = kind;
    }

    public ItemDomainLocation getLocation() {
        return location;
    }

    public String getValue() {
        return value;
    }

    public String getLabel() {
        return label;
    }

    public String getDisplayLabel() {
        // Trailing marker signals that picking the entry drills into its children.
        return hasChildren && kind == Kind.LOCATION ? label + PATH_SEPARATOR : label;
    }

    public boolean isHasChildren() {
        return hasChildren;
    }

    public Kind getKind() {
        return kind;
    }

    public boolean isDrillDown() {
        return kind == Kind.LOCATION && hasChildren;
    }
}
