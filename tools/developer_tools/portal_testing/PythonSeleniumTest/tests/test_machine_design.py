#!/usr/bin/env python

"""
Copyright (c) UChicago Argonne, LLC. All rights reserved.
See LICENSE file.
"""

import time

from cdbSeleniumModules.machineDesign import MachineDesign
from tests.base import CdbPortalTestCase


class MachineDesignTest(CdbPortalTestCase):

    MACHINE_DESIGN_CSV_PATH = 'data/md-test.csv'
    MACHINE_DESIGN_PROJECT = 'APS-U'
    # Test DB locations: Building 1 contains Room 104 and Room 105.
    LOCATION_DRILL_PATH = ['Building 1', 'Room 104']
    LOCATION_SEARCH_TEXT = 'Room 105'
    LOCATION_SEARCH_PATH = ['Building 1', 'Room 105']

    def setUp(self):
        super().setUp()
        self.machine_design = MachineDesign(self.driver)

    def test_machine_design(self):
        self.machine_design.navigate_to_machine_design()
        self.machine_design.input_hierarchy_from_sample_file(csvFile=self.MACHINE_DESIGN_CSV_PATH,
                                                             project=self.MACHINE_DESIGN_PROJECT)

    def test_machine_design_create_page(self):
        self.machine_design.navigate_to_machine_design()
        self.machine_design.test_create_page_location(self,
                                                      name='Location Picker Test %d' % int(time.time()),
                                                      project=self.MACHINE_DESIGN_PROJECT,
                                                      drill_path=self.LOCATION_DRILL_PATH,
                                                      search_text=self.LOCATION_SEARCH_TEXT,
                                                      search_path=self.LOCATION_SEARCH_PATH)

    def test_machine_design_child_location_starts_at_parent(self):
        stamp = int(time.time())
        self.machine_design.navigate_to_machine_design()
        self.machine_design.test_child_location_starts_at_parent(self,
                                                                name='Parent Location Test %d' % stamp,
                                                                child_name='Child Location Test %d' % stamp,
                                                                project=self.MACHINE_DESIGN_PROJECT,
                                                                location_path=self.LOCATION_DRILL_PATH)

    def test_machine_design_export(self):
        self.machine_design.navigate_to_machine_design()
        self.machine_design.filter_machine()
        self.machine_design.export_machine(self)

    def test_machine_design_import(self):
        self.machine_design.navigate_to_machine_design()
        self.machine_design.import_machine(self)

    def test_machine_design_details_page(self):
        self.machine_design.navigate_to_machine_design()
        self.machine_design.test_detail_page(self)

    def test_machine_pages(self):
        self.machine_design.navigate_to_machine_design()
        self.machine_design.test_machine_pages()
