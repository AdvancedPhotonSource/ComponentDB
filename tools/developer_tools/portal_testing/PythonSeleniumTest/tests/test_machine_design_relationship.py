#!/usr/bin/env python

"""
Copyright (c) UChicago Argonne, LLC. All rights reserved.
See LICENSE file.

Generic machine relationship hierarchies (Design > Relationships).

Builds this hierarchy from test-database machines (children of "Machine2"),
with C linked under both A and B:

    <root>
    +-- Item with Ports 1  (A)
    |   +-- Item with Ports 3  (C)
    +-- Item with Ports 2  (B)
        +-- Item with Ports 3  (C)

Each test uses its own uniquely named root, removes its links and moves the
root to trash; only relationship links to the test-database machines are
added and removed.
"""

import time

from cdbSeleniumModules.machineDesignRelationship import MachineDesignRelationship
from tests.base import CdbPortalTestCase


class MachineDesignRelationshipTest(CdbPortalTestCase):

    PROJECT = 'APS-U'
    # Standard machines (no entity type) in the test database, all under "Machine2".
    MACHINE_FILTER = 'Item with Ports'
    MACHINE_A = 'Item with Ports 1'
    MACHINE_B = 'Item with Ports 2'
    MACHINE_C = 'Item with Ports 3'

    def setUp(self):
        super().setUp()
        self.relationship = MachineDesignRelationship(self.driver)
        self.root = 'Selenium Beam Path %d' % int(time.time() * 1000)

    def build_hierarchy(self):
        rel = self.relationship
        rel.navigate_to_relationships()
        rel.add_hierarchy_root(self.root, 'Created by Selenium relationship test', self.PROJECT)

        # One panel session: the left target changes, the filtered machine list stays open.
        rel.open_specify_related_node([self.root])
        rel.filter_machines(self.MACHINE_FILTER)
        rel.add_related([self.root], self.MACHINE_A)
        rel.add_related([self.root], self.MACHINE_B)
        rel.add_related([self.root, self.MACHINE_A], self.MACHINE_C)
        rel.add_related([self.root, self.MACHINE_B], self.MACHINE_C)
        rel.close_selection_panel()

    def cleanup(self):
        # Never mask the original failure; report what to remove by hand.
        rel = self.relationship
        try:
            rel.navigate_to_relationships()
            for machine in (self.MACHINE_A, self.MACHINE_B):
                if rel.find_tree_row_xpath([self.root, machine]) is not None:
                    rel.remove_relationship([self.root, machine])
            rel.move_root_to_trash(self.root)
        except Exception as ex:
            print('Cleanup failed; remove relationships of "%s" and move it to trash manually: %s' % (self.root, ex))

    def test_build_relationship_hierarchy(self):
        rel = self.relationship
        try:
            self.build_hierarchy()

            self.assertEqual(sorted(rel.tree_children([self.root])), [self.MACHINE_A, self.MACHINE_B])
            self.assertEqual(rel.tree_children([self.root, self.MACHINE_A]), [self.MACHINE_C])
            self.assertEqual(rel.tree_children([self.root, self.MACHINE_B]), [self.MACHINE_C])
        finally:
            self.cleanup()

    def test_remove_keeps_node_under_other_parent(self):
        rel = self.relationship
        try:
            self.build_hierarchy()

            # C stays under B, so only the C -> A link is listed and removed.
            links = rel.open_remove_relationship([self.root, self.MACHINE_A, self.MACHINE_C])
            self.assertEqual(links, [rel.link_label(self.MACHINE_C, self.MACHINE_A)])
            rel.confirm_remove_relationship()

            rel.navigate_to_relationships()
            self.assertIsNone(rel.find_tree_row_xpath([self.root, self.MACHINE_A, self.MACHINE_C]),
                              msg='%s still shown under %s' % (self.MACHINE_C, self.MACHINE_A))
            self.assertEqual(rel.tree_children([self.root, self.MACHINE_B]), [self.MACHINE_C],
                             msg='%s must remain under %s' % (self.MACHINE_C, self.MACHINE_B))
            self.assertEqual(sorted(rel.tree_children([self.root])), [self.MACHINE_A, self.MACHINE_B])
        finally:
            self.cleanup()

    def test_remove_branch_keeps_shared_child(self):
        rel = self.relationship
        try:
            self.build_hierarchy()

            # A has no other parent, so its branch goes; C is still under B and is kept there.
            links = rel.open_remove_relationship([self.root, self.MACHINE_A])
            self.assertEqual(sorted(links), sorted([rel.link_label(self.MACHINE_A, self.root),
                                                    rel.link_label(self.MACHINE_C, self.MACHINE_A)]))
            rel.confirm_remove_relationship()

            rel.navigate_to_relationships()
            self.assertEqual(rel.tree_children([self.root]), [self.MACHINE_B])
            self.assertEqual(rel.tree_children([self.root, self.MACHINE_B]), [self.MACHINE_C],
                             msg='%s must remain under %s' % (self.MACHINE_C, self.MACHINE_B))
        finally:
            self.cleanup()
