#!/usr/bin/env python

"""
Copyright (c) UChicago Argonne, LLC. All rights reserved.
See LICENSE file.

Generic machine relationship hierarchies (Design > Relationships, e.g. Beam Path).
"""

from selenium.common.exceptions import StaleElementReferenceException
from selenium.webdriver import ActionChains
from selenium.webdriver.common.by import By
from selenium.webdriver.support import expected_conditions as EC
# Timeouts include page diagnostics (URL, messages, console errors) and save a screenshot.
from cdbSeleniumModules.diagnosticWait import DiagnosticWebDriverWait as WebDriverWait

from cdbSeleniumModules.machineDesign import MachineDesign


class MachineDesignRelationship(MachineDesign):

	VIEW_BASE_NAME = 'itemDomainMachineDesignRelationship'
	LIST_URL_PART = '%s/list' % VIEW_BASE_NAME

	# Left hierarchy (shared machine design list template, empty viewId).
	LEFT_TABLE_ID = 'itemMachineDesignListForm:itemMachineDesignListDataTable'
	# Right "select machine" panel (itemDomainMachineDesignSelectMachinePanelTemplate.xhtml); matched by structure.
	SELECT_PANEL_XPATH = '//*[contains(@id, "selectMachinePanel") and contains(@class, "ui-panel")]'
	RIGHT_TBODY_XPATH = SELECT_PANEL_XPATH + '//tbody[contains(@class, "ui-treetable-data")]'
	RIGHT_NAME_FILTER_XPATH = SELECT_PANEL_XPATH + '//input[contains(@id, "nameMdFilter")]'
	ADD_BUTTON_XPATH = SELECT_PANEL_XPATH + '//button[.//span[text()="Add"]]'
	DONE_BUTTON_XPATH = SELECT_PANEL_XPATH + '//button[.//span[text()="Done"]]'
	TARGET_PROMPT_XPATH = SELECT_PANEL_XPATH + '//*[contains(@class, "listConfigurationTreeSelectionTarget")]'

	ROOT_CONTEXT_MENU_ID = 'machineDesignDualViewMachineDesignRelationshipContextMenu'
	NODE_CONTEXT_MENU_ID = 'machineDesignDualViewMachineDesignRelationshipNodeContextMenu'
	SPECIFY_RELATED_TEXT = 'Specify related node'
	REMOVE_RELATIONSHIP_TEXT = 'Remove relationship'

	REMOVE_DIALOG_XPATH = '//*[contains(@id, "removeRelationshipDialog") and contains(@class, "ui-dialog")]'
	REMOVE_DIALOG_ITEMS_XPATH = REMOVE_DIALOG_XPATH + '//li'
	REMOVE_DIALOG_YES_XPATH = REMOVE_DIALOG_XPATH + '//button[.//span[text()="Yes"]]'

	ARROW = '\u2192'

	def navigate_to_relationships(self):
		self._navigate_to_dropdown('designMenubarDropdownButton', 'machineRelationshipMenubarButton', self.LIST_URL_PART)
		self._wait_for_ui_idle()

	def add_hierarchy_root(self, name, description, project):
		"""Create a top-level node (defines the hierarchy) and return to the list."""
		self._fill_machine_design_create_form(name, description, project)
		self._wait_for_visible_id(self.CREATE_SAVE_BUTTON_ID)
		self._click_on_id(self.CREATE_SAVE_BUTTON_ID)
		self._wait_for_url_contains('%s/view' % self.VIEW_BASE_NAME)
		self.navigate_to_relationships()

	# ---- Left hierarchy tree -------------------------------------------------

	def _child_rows_xpath(self, table_id, parent_row_key):
		# PrimeFaces row ids are <table>_node_<rowKey>; child keys append _<index>.
		if parent_row_key is None:
			prefix = '%s_node_' % table_id
		else:
			prefix = '%s_node_%s_' % (table_id, parent_row_key)
		return ('//tbody[@id="%s_data"]/tr[starts-with(@id, "%s") and not(contains(substring-after(@id, "%s"), "_"))]'
				% (table_id, prefix, prefix))

	def _row_by_name_xpath(self, table_id, parent_row_key, name):
		return self._child_rows_xpath(table_id, parent_row_key) + '[.//div[@class="mdName" and normalize-space(text())="%s"]]' % name

	def _row_key(self, row):
		return row.get_attribute('id').split('_node_', 1)[1]

	def _expand_row(self, table_id, row_xpath, row_key):
		toggler_xpath = row_xpath + '/td[1]//span[contains(@class, "ui-treetable-toggler")]'
		togglers = self.driver.find_elements(By.XPATH, toggler_xpath)
		if not togglers or not togglers[0].is_displayed():
			# Leaf node.
			return False
		if 'ui-icon-triangle-1-e' in (togglers[0].get_attribute('class') or ''):
			self._wait_for_ui_idle()
			togglers[0].click()
			self._wait_for_ui_idle()
		WebDriverWait(self.driver, self.UI_ACTION_TIMEOUT).until(
			lambda driver: driver.find_elements(By.XPATH, self._child_rows_xpath(table_id, row_key)))
		return True

	def _find_tree_row(self, path, table_id):
		"""Expand along ``path`` (names from the top-level node); returns (row xpath, row key) or (None, None)."""
		self._wait_for_ui_idle()
		row_key = None
		row_xpath = None
		for depth, name in enumerate(path):
			if depth > 0 and not self._expand_row(table_id, row_xpath, row_key):
				return None, None
			rows = self.driver.find_elements(By.XPATH, self._row_by_name_xpath(table_id, row_key, name))
			if not rows:
				return None, None
			row_key = self._row_key(rows[0])
			# Pin to this row; names may repeat under other parents.
			row_xpath = '//tr[@id="%s_node_%s"]' % (table_id, row_key)
		return row_xpath, row_key

	def find_tree_row_xpath(self, path, table_id=LEFT_TABLE_ID):
		"""Xpath of the node at ``path`` or None when it is not shown there."""
		return self._find_tree_row(path, table_id)[0]

	def get_tree_row_xpath(self, path, table_id=LEFT_TABLE_ID):
		row_xpath = self.find_tree_row_xpath(path, table_id)
		if row_xpath is None:
			raise AssertionError('Node not found in hierarchy: %s' % ' > '.join(path))
		return row_xpath

	def tree_children(self, path, table_id=LEFT_TABLE_ID):
		"""Names of the children shown under the node at ``path``."""
		row_xpath, row_key = self._find_tree_row(path, table_id)
		if row_xpath is None:
			raise AssertionError('Node not found in hierarchy: %s' % ' > '.join(path))
		if not self._expand_row(table_id, row_xpath, row_key):
			return []
		rows = self.driver.find_elements(By.XPATH, self._child_rows_xpath(table_id, row_key))
		return [row.find_element(By.XPATH, './/div[@class="mdName"]').get_attribute('textContent').strip() for row in rows]

	def _click_row(self, row_xpath):
		# Click the name cell; the toggler would only expand/collapse.
		for attempt in range(self.CLICK_RETRY_COUNT):
			try:
				self._wait_for_ui_idle()
				cell = self._wait_for_visible_xpath(row_xpath + '//div[@class="mdName"]/..')
				ActionChains(self.driver).move_to_element(cell).click().perform()
				self._wait_for_ui_idle()
				return
			except StaleElementReferenceException:
				if attempt == self.CLICK_RETRY_COUNT - 1:
					raise

	# ---- Adding related machines ---------------------------------------------

	def open_specify_related_node(self, path):
		"""Open the machine selection panel from the context menu of the node at ``path``."""
		menu_id = self.ROOT_CONTEXT_MENU_ID if len(path) == 1 else self.NODE_CONTEXT_MENU_ID
		row_xpath = self.get_tree_row_xpath(path)
		self._context_click_x_path(row_xpath + '/td[1]', self.MENU_ITEM_BY_TEXT_XPATH_FORMULA % (menu_id, self.SPECIFY_RELATED_TEXT))
		self._wait_for_visible_xpath(self.RIGHT_NAME_FILTER_XPATH)
		self._wait_for_ui_idle()

	def select_target(self, path):
		"""Pick the node machines are added to; the left tree stays selectable while the panel is open."""
		self._click_row(self.get_tree_row_xpath(path))
		WebDriverWait(self.driver, self.UI_ACTION_TIMEOUT).until(
			EC.text_to_be_present_in_element((By.XPATH, self.TARGET_PROMPT_XPATH), 'Adding to: %s' % path[-1]))

	def filter_machines(self, filter_text):
		name_filter = self._wait_for_visible_xpath(self.RIGHT_NAME_FILTER_XPATH)
		name_filter.clear()
		name_filter.send_keys(filter_text + '\n')
		self._wait_for_ui_idle()

	def select_machine(self, name):
		"""Select a machine in the filtered right tree (matches by name anywhere in the tree)."""
		row_xpath = self.RIGHT_TBODY_XPATH + '/tr[.//div[@class="mdName" and normalize-space(text())="%s"]]' % name
		WebDriverWait(self.driver, self.UI_ACTION_TIMEOUT).until(
			EC.presence_of_element_located((By.XPATH, row_xpath)))
		self._click_row(row_xpath)

		# Selection re-renders the dual view (onCompleteSelectMachine).
		def selected(driver):
			try:
				row = driver.find_element(By.XPATH, row_xpath)
				return row.get_attribute('aria-selected') == 'true' or 'ui-state-highlight' in (row.get_attribute('class') or '')
			except Exception:
				return False

		WebDriverWait(self.driver, self.UI_ACTION_TIMEOUT).until(selected)

	def add_selected_machine(self):
		self._wait_until_enabled_by_xpath(self.ADD_BUTTON_XPATH).click()
		self._wait_for_ui_idle()
		# Panel stays open for the next add.
		self._wait_for_visible_xpath(self.ADD_BUTTON_XPATH)

	def add_related(self, target_path, machine_name):
		self.select_target(target_path)
		self.select_machine(machine_name)
		self.add_selected_machine()
		WebDriverWait(self.driver, self.UI_ACTION_TIMEOUT).until(
			lambda driver: self.find_tree_row_xpath(target_path + [machine_name]) is not None)

	def close_selection_panel(self):
		self._wait_for_clickable_xpath(self.DONE_BUTTON_XPATH).click()
		# Done does a full (non-ajax) request.
		self._wait_for_invisible_by_xpath(self.SELECT_PANEL_XPATH)
		self._wait_for_ui_idle()

	# ---- Removing ------------------------------------------------------------

	def open_remove_relationship(self, path):
		"""Open the remove dialog for the node at ``path``; returns the listed links ("child → parent")."""
		row_xpath = self.get_tree_row_xpath(path)
		self._context_click_x_path(row_xpath + '/td[1]', self.MENU_ITEM_BY_TEXT_XPATH_FORMULA % (self.NODE_CONTEXT_MENU_ID, self.REMOVE_RELATIONSHIP_TEXT))
		self._wait_for_visible_xpath(self.REMOVE_DIALOG_XPATH)
		self._wait_for_ui_idle()
		return [item.text.strip() for item in self.driver.find_elements(By.XPATH, self.REMOVE_DIALOG_ITEMS_XPATH)]

	def confirm_remove_relationship(self):
		self._wait_until_enabled_by_xpath(self.REMOVE_DIALOG_YES_XPATH).click()
		self._wait_for_invisible_by_xpath(self.REMOVE_DIALOG_XPATH)
		self._wait_for_ui_idle()

	def remove_relationship(self, path):
		links = self.open_remove_relationship(path)
		self.confirm_remove_relationship()
		return links

	def link_label(self, child, parent):
		return '%s %s %s' % (child, self.ARROW, parent)

	def move_root_to_trash(self, name):
		row_xpath = self.get_tree_row_xpath([name])
		self._context_click_x_path(row_xpath + '/td[1]', self.MENU_ITEM_BY_TEXT_XPATH_FORMULA % (self.ROOT_CONTEXT_MENU_ID, 'Move to Trash'))
		yes_button = WebDriverWait(self.driver, self.UI_ACTION_TIMEOUT).until(
			EC.element_to_be_clickable((By.ID, self.MOVE_TO_TRASH_YES_BUTTON_ID)))
		yes_button.click()
		self._wait_for_invisible_by_id(self.MOVE_TO_TRASH_YES_BUTTON_ID, timeout=self.UI_ACTION_TIMEOUT)
		self._wait_for_ui_idle()
