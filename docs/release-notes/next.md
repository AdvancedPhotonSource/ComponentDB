# Machine Design

* Added generic machine relationship hierarchies, available from Design > Relationships.
  * The top-level node defines what the hierarchy represents, e.g. Beam Path for the components in the path of the beam.
  * Machine elements can belong to several hierarchies and have multiple parents within one; each hierarchy is kept separate.
  * Related elements can be reordered with Move up / Move down.
* Relationship hierarchies (Relationships, Control) now support adding several related machines in one session.
  * The hierarchy on the left stays selectable while the machine selection panel is open; pick a node, select a machine, and click Add.
  * The panel and its filtered results stay open after each add until Done is clicked.
* Added "Show in relationship hierarchy" to the machine design Relationship context menu.

# Bug Fixes

* Removing a relationship in the Control (and Power) hierarchy no longer removes children that are still shown under another parent.
  * Only the selected link is removed; the node's child links are removed only when it has no other parent in the hierarchy.
  * Links that only apply under the removed link ("New relationship only links to parent") are removed with it.
  * The confirmation dialog lists the exact relationships that will be removed.
* View/Edit details and the info button in relationship hierarchies (Control, Power, Relationships) now open the standard machine design view page.
  * Hierarchy nodes can be edited from the view page; linked machine elements open their regular machine design view.
  * The Control view lists the controlled machine elements; List returns to the node in the hierarchy.
