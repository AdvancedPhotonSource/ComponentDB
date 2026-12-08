# Machine Design

* Added generic machine relationship hierarchies, available from Design > Relationships.
  * The top-level node defines what the hierarchy represents, e.g. Beam Path for the components in the path of the beam.
  * Machine elements can belong to several hierarchies and have multiple parents within one; each hierarchy is kept separate.
  * Related elements can be reordered with Move up / Move down.
* Relationship hierarchies (Relationships, Control) now support adding several related machines in one session.
  * The hierarchy on the left stays selectable while the machine selection panel is open; pick a node, select a machine, and click Add.
  * The panel and its filtered results stay open after each add until Done is clicked.
* Added "Show in relationship hierarchy" to the machine design Relationship context menu.
