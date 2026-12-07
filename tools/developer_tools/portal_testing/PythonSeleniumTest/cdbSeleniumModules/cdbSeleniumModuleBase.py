#!/usr/bin/env python

"""
Copyright (c) UChicago Argonne, LLC. All rights reserved.
See LICENSE file.
"""
import os
import time

from selenium import webdriver
from selenium.common.exceptions import ElementClickInterceptedException, ElementNotInteractableException, NoSuchElementException, StaleElementReferenceException
from selenium.webdriver import ActionChains
# Timeouts include page diagnostics (URL, messages, console errors) and save a screenshot.
from cdbSeleniumModules.diagnosticWait import DiagnosticWebDriverWait as WebDriverWait
from selenium.webdriver.support import expected_conditions as EC
from selenium.webdriver.common.by import By

from cdbSeleniumModules.cdbSeleniumModuleDecorators import add_stale_protection

GROWL_MESSAGE_CONTAINER = '//*[@id="messages_container"]/div/div'
GROWL_MESSAGE_CONTAINER_2 = '//*[@id="messages_container"]/div[2]/div'
GROWL_MESSAGE_CLOSE_BUTTON = GROWL_MESSAGE_CONTAINER + '/div[1]'

class CdbSeleniumModuleBase:

	WAIT_FOR_ELEMENT_TIMEOUT = 10
	VISIBLE_ID_TIMEOUT = 10
	# Ceiling, not a fixed wait: name/identifier fields send one request per keystroke, slow under parallel load.
	AJAX_IDLE_TIMEOUT = 30
	CLICK_RETRY_COUNT = 5
	CLICK_RETRY_DELAY = 0.1
	LOADING_DIALOG_ID = 'loadingDialog'

	def __init__(self, driver):
		self.driver = driver

		assert isinstance(self.driver, webdriver.Chrome)

	def _clear_notifications(self):
		growl_container = 0
		while growl_container is not None:
			time.sleep(0.5)
			try:
				growl_container = self._find_by_xpath(GROWL_MESSAGE_CONTAINER)
			except NoSuchElementException:
				growl_container = None
			try:
				next_growl = self._find_by_xpath(GROWL_MESSAGE_CONTAINER_2)
			except NoSuchElementException:
				next_growl = None

			if growl_container is not None:
				growl_close = self._find_by_xpath(GROWL_MESSAGE_CLOSE_BUTTON)
				action = ActionChains(self.driver)
				action.move_to_element(growl_container)
				action.perform()
				time.sleep(.1)
				try:
					growl_close.click()
				except ElementNotInteractableException:
					self._click_using_javascript(growl_close)
				time.sleep(0.5)

				growl_container = next_growl

	def _navigate_to_dropdown(self, dropdownId, buttonId, urlPartContains):
		dropdownElement = self._find_by_id(dropdownId)
		action = ActionChains(self.driver)
		action.move_to_element(dropdownElement)
		action.perform()

		time.sleep(0.5)
		self._wait_for_id_and_click(buttonId)

		WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
			EC.url_contains(urlPartContains))

	def _click_using_javascript(self, element):
		self.driver.execute_script('arguments[0].click()', element)

	def _click_on_xpath(self, id):
		self._wait_for_ui_idle()
		element = self._find_by_xpath(id)
		element.click()

	def _click_on_id(self, id):
		self._wait_for_ui_idle()
		element = self._find_by_id(id)
		element.click()

	def _type_in_id(self, id, text):
		input = self._find_by_id(id)
		input.send_keys(text)

	def _find_by_id(self, id):
		return self.driver.find_element(by=By.ID, value=id)

	def _find_by_xpath(self, xpath):
		return self.driver.find_element(by=By.XPATH, value=xpath)

	def _wait_for_id_and_click(self, id):
		for attempt in range(self.CLICK_RETRY_COUNT):
			try:
				self._wait_for_ui_idle()
				element = self._wait_for_clickable_id(id)
				element.click()
				return
			except (ElementClickInterceptedException, StaleElementReferenceException):
				if attempt < self.CLICK_RETRY_COUNT - 1:
					time.sleep(self.CLICK_RETRY_DELAY)
					continue
				raise

	def _wait_for_visible_id(self, id):
		return self._wait_for_visible(By.ID, id)

	def _wait_for_invisible_loading_dialog(self, timeout=VISIBLE_ID_TIMEOUT):
		self._wait_for_invisible_by_id(self.LOADING_DIALOG_ID, timeout)

	def _wait_for_ui_idle(self):
		# PF16's modal loadingDialog root covers the viewport, so clicks during a request are intercepted.
		self._wait_for_ajax_idle()
		self._wait_for_invisible_loading_dialog()

	def _wait_for_visible_xpath(self, xpath):
		return self._wait_for_visible(By.XPATH, xpath)

	def _wait_for_visible(self, by, identifier):
		return WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
			EC.visibility_of_element_located((by, identifier)))

	def _wait_for_invisible_by_id(self, identifier, timeout=VISIBLE_ID_TIMEOUT):
		return self._wait_for_invisible(By.ID, identifier, timeout)

	def _wait_for_invisible_by_xpath(self, xpath):
		return self._wait_for_invisible(By.XPATH, xpath)

	def _wait_for_invisible(self, by, identifier, timeout=VISIBLE_ID_TIMEOUT):
		return WebDriverWait(self.driver, timeout).until(
			EC.invisibility_of_element((by, identifier)))

	def _wait_for_clickable_id(self, id):
		return self._wait_for_clickable(By.ID, id)

	def _wait_for_clickable_xpath(self, xpath):
		return self._wait_for_clickable(By.XPATH, xpath)

	def _wait_for_clickable(self, by, identifier):
		return WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
			EC.element_to_be_clickable((by, identifier)))

	def _wait_for_id(self, id):
		return self._wait_for(By.ID, id)

	def _wait_for_css_selector(self, selector):
		return self._wait_for(By.CSS_SELECTOR, selector)

	def _wait_for_xpath(self, xpath):
		return self._wait_for(By.XPATH, xpath)

	def _wait_for(self, by, identifier):
		return WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
			EC.presence_of_element_located((by, identifier))
		)

	def _wait_for_url_contains(self, urlSubstring):
		WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(EC.url_contains(urlSubstring))

	def _wait_until_enabled_by_xpath(self, xpath):
		# Raise (with diagnostics) on timeout; returning None surfaced later as an opaque null.click().
		# No visibility check: submenu items stay hidden and are clicked via JavaScript.
		def xpath_enabled(driver):
			try:
				for element in driver.find_elements(By.XPATH, xpath):
					if 'ui-state-disabled' not in (element.get_attribute('class') or ''):
						return element
			except StaleElementReferenceException:
				pass
			return False

		return WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(xpath_enabled)

	def _wait_for_ajax_idle(self):
		# Clicking while an update is in flight acts on DOM that the response is about to replace.
		def primefaces_ajax_queue_empty(driver):
			return driver.execute_script(
				'return !window.PrimeFaces || !PrimeFaces.ajax || PrimeFaces.ajax.Queue.isEmpty();')

		WebDriverWait(self.driver, CdbSeleniumModuleBase.AJAX_IDLE_TIMEOUT).until(primefaces_ajax_queue_empty)

	@add_stale_protection
	def _wait_for_clickable_id_with_stale_protection(self,id):
		self._wait_for_visible_id(id)

	@add_stale_protection
	def _click_on_id_with_stale_protection(self, identifier):
		self._click_on_id(identifier)

	@add_stale_protection
	def _click_on_x_path_with_stale_protection(self, xpath):
		self._click_on_xpath(xpath)

	@add_stale_protection
	def _get_attribute_in_xpath_with_stale_protection(self, attribute, xpath):
		element = self._find_by_xpath(xpath)
		return element.get_attribute(attribute)

	# Drill-down location autocomplete (locatableItem/private/locatableItemLocationAutoComplete.xhtml).
	LOCATION_PATH_SEPARATOR = ' \u203a '
	LOCATION_AUTOCOMPLETE_INPUT_XPATH = '//span[contains(@id, "locationPathAutoComplete")]//input[contains(@class, "ui-autocomplete-input")]'
	LOCATION_AUTOCOMPLETE_DROPDOWN_XPATH = '//span[contains(@id, "locationPathAutoComplete")]//button[contains(@class, "ui-autocomplete-dropdown")]'
	# Entries with children carry a trailing separator marker.
	LOCATION_SUGGESTION_XPATH_FORMULA = ('//*[contains(@class, "locationPathAutoCompletePanel")]'
										 '//li[contains(@class, "ui-autocomplete-item")]'
										 '[normalize-space(.)="%s" or normalize-space(.)="%s \u203a"]')
	LOCATION_PICKER_TIMEOUT = 30

	def _get_location_autocomplete_value(self):
		return self._find_by_xpath(self.LOCATION_AUTOCOMPLETE_INPUT_XPATH).get_attribute('value').strip()

	def _click_location_suggestion(self, label):
		xpath = self.LOCATION_SUGGESTION_XPATH_FORMULA % (label, label)
		for attempt in range(self.CLICK_RETRY_COUNT):
			try:
				WebDriverWait(self.driver, self.LOCATION_PICKER_TIMEOUT).until(
					EC.visibility_of_element_located((By.XPATH, xpath))).click()
				break
			except (ElementClickInterceptedException, StaleElementReferenceException):
				if attempt == self.CLICK_RETRY_COUNT - 1:
					raise
				time.sleep(self.CLICK_RETRY_DELAY)
		self._wait_for_ajax_idle()

	def _wait_for_location_autocomplete_value(self, expected):
		WebDriverWait(self.driver, self.LOCATION_PICKER_TIMEOUT).until(
			lambda driver: self._get_location_autocomplete_value() == expected)

	def _select_location_by_drill_down(self, path):
		"""Pick a leaf location by opening the dropdown and drilling one level per path entry."""
		self._wait_for_ui_idle()
		self._wait_for_clickable_xpath(self.LOCATION_AUTOCOMPLETE_INPUT_XPATH).clear()
		# dropdownMode=current: an empty input lists the top level.
		self._wait_for_clickable_xpath(self.LOCATION_AUTOCOMPLETE_DROPDOWN_XPATH).click()
		for name in path:
			self._click_location_suggestion(name)
		self._wait_for_location_autocomplete_value(self.LOCATION_PATH_SEPARATOR.join(path))

	def _select_location_by_search(self, search_text, expected_path):
		"""Pick a leaf location from the global name search; results are labeled by full path."""
		self._wait_for_ui_idle()
		location_input = self._wait_for_clickable_xpath(self.LOCATION_AUTOCOMPLETE_INPUT_XPATH)
		location_input.clear()
		location_input.send_keys(search_text)
		expected = self.LOCATION_PATH_SEPARATOR.join(expected_path)
		self._click_location_suggestion(expected)
		self._wait_for_location_autocomplete_value(expected)

	def _read_data_table(self, form_name, table_id):
		headerRowXpath = '//*[@id="%s:%sContent_head"]/tr' % (form_name, table_id)
		header = self._wait_for_xpath(headerRowXpath)

		header_cells = header.find_elements(by=By.TAG_NAME, value="th")
		header_titles = []

		for h_cell in header_cells:
			header_text = h_cell.text
			header_titles.append(header_text)

		data_id = "%s:%sContent_data" % (form_name, table_id)
		data = self._find_by_id(data_id)
		rows = data.find_elements(by=By.TAG_NAME, value='tr')

		table_data = []

		for row in rows:
			cells = row.find_elements(by=By.TAG_NAME, value='td')

			row_data = {}
			for i, val in enumerate(cells):
				key = header_titles[i]
				row_data[key] = val.text

			table_data.append(row_data)

		return table_data

	def _import_next_step(self, form_name):
		next_step_id = '%s:importWizardNextButton' % form_name
		self._wait_for_clickable_id_with_stale_protection(next_step_id)
		self._click_on_id_with_stale_protection(next_step_id)


	def _import_navigate_to_verification_data_table(self, form_name, import_file_name, additional_pre_file_step=None):		
		# Select Format
		self._wait_for_clickable_id_with_stale_protection('%s:importWizardSelectFormatMenu' % form_name)
		self._click_on_id('%s:importWizardSelectFormatMenu' % form_name)
		self._wait_for_id_and_click('%s:importWizardSelectFormatMenu_1' % form_name)	
		self._import_next_step(form_name)

		# Select Mode
		self._wait_for_id_and_click('%s:importWizardRadioCreate' % form_name)
		self._import_next_step(form_name)		

		if additional_pre_file_step:
			additional_pre_file_step()

		# Enter file into upload
		upload_input_id = '%s:importWizardSelectFileUpload_input' % form_name
		upload_input = self._wait_for_id(upload_input_id)

		rel_path = 'data/' + import_file_name
		abs_path = os.path.abspath(rel_path)
		upload_input.send_keys(abs_path)

		self._import_next_step(form_name)

		table_data = self._read_data_table(form_name, 'importWizardTable')

		return table_data

	def _import_complete(self, form_name, view_base_name):
		next_step_id = '%s:importWizardNextButton' % form_name
		self._wait_for_clickable_id_with_stale_protection(next_step_id)
		self._click_on_id_with_stale_protection(next_step_id)

		time.sleep(1)

		# A failed import still enables Finish and returns to the list, so check the result text.
		result_panel = self._wait_for_visible_id('%s:importWizardResultsPanel' % form_name)
		result_text = result_panel.text.strip()
		if not result_text.startswith('Operation succeeded'):
			raise AssertionError('Import did not succeed: %s' % result_text)

		finish_id = '%s:importWizardFinishButton' % form_name
		self._wait_for_clickable_id_with_stale_protection(finish_id)
		self._click_on_id_with_stale_protection(finish_id)

		self._wait_for_url_contains('%s/list' % view_base_name)

	def _navigate_to_export_from_list(self, list_form_name, entity_type_name):
		self._wait_for_id_and_click('%s:%sExportButton' % (list_form_name, entity_type_name))

	def _export(self, form_name, result_file_name, test, has_levels=False):
		self._wait_for_clickable_id_with_stale_protection('%s:exportWizardSelectFormatMenu' % form_name)
		self._click_on_id('%s:exportWizardSelectFormatMenu' % form_name)
		self._wait_for_id_and_click('%s:exportWizardSelectFormatMenu_1' % form_name)

		next_step_id = '%s:exportWizardNextButton' % form_name
		self._wait_for_clickable_id_with_stale_protection(next_step_id)
		self._click_on_id_with_stale_protection(next_step_id)

		export_opt_radio_id = "%s:exportWizardRadioExport" % form_name
		self._wait_for_clickable_id_with_stale_protection(export_opt_radio_id)
		self._click_on_id_with_stale_protection(export_opt_radio_id)

		if has_levels:
			self._wait_for_clickable_id_with_stale_protection(next_step_id)
			self._click_on_id_with_stale_protection(next_step_id)

			num_levels_id = '%s:optionExportNumLevelsOption' % form_name
			self._wait_for_id(num_levels_id)
			self._type_in_id(num_levels_id, 9999999)

		self._wait_for_clickable_id_with_stale_protection(next_step_id)
		self._click_on_id_with_stale_protection(next_step_id)

		self._wait_for_invisible_loading_dialog(timeout=50)

		self._wait_for_clickable_id_with_stale_protection(next_step_id)
		self._click_on_id_with_stale_protection(next_step_id)

		self._wait_for_invisible_loading_dialog(timeout=50)

		download_button_id = "%s:exportWizardFileDownloadButton" % form_name
		self._wait_for_clickable_id_with_stale_protection(download_button_id)
		self._click_on_id_with_stale_protection(download_button_id)

		test.verify_file_downloaded(result_file_name)

	def _expand_panel(self, form_name, panel_id):
		panel = self._wait_for_id('%s:%s' % (form_name, panel_id))
		content = panel.find_element(by=By.CSS_SELECTOR, value='.ui-panel-content')
		if not content.is_displayed():
			self._click_on_id('%s:%s_toggler' % (form_name, panel_id))
			WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
				lambda driver: content.is_displayed())

	def _add_log_to_item(self, form_name, entity_name, log_entry, needs_toggler=True):
		if needs_toggler:
			self._expand_panel(form_name, '%sViewLogEntriesPanel' % entity_name)
		self._wait_for_id_and_click('%s:%sLogAddButton' % (form_name, entity_name))
		logEntry = self._wait_for_id('%s:logEntryValue' % form_name)

		logEntry.send_keys(log_entry)
		self._click_on_id('%s:%sSaveLogButton' % (form_name, entity_name))

		newLogEntrySelector = "#%s\\3a %sLogListDataTable\\3a 0\\3a logEntryColumnCellEditor > div.ui-cell-editor-output" % (form_name, entity_name)
		WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(EC.text_to_be_present_in_element((By.CSS_SELECTOR, newLogEntrySelector), log_entry))

	def _log_row_xpath(self, form_name, entity_name, row_index):
		return '//tbody[@id="%s:%sLogListDataTable_data"]/tr[%d]' % (form_name, entity_name, row_index + 1)

	def _edit_log_on_item(self, form_name, entity_name, new_text, row_index=0, needs_toggler=True):
		"""Replace a log entry's text through the log table row editor."""
		if needs_toggler:
			self._expand_panel(form_name, '%sViewLogEntriesPanel' % entity_name)
		row_xpath = self._log_row_xpath(form_name, entity_name, row_index)
		self._click_using_javascript(self._wait_for_visible_xpath(
			row_xpath + '//a[contains(@class, "ui-row-editor-pencil")]'))
		text_area = self._wait_for_visible_id('%s:%sLogListDataTable:%d:logEntry' % (form_name, entity_name, row_index))
		text_area.clear()
		text_area.send_keys(new_text)
		self._click_using_javascript(self._wait_for_visible_xpath(
			row_xpath + '//a[contains(@class, "ui-row-editor-check")]'))
		output_selector = "#%s\\3a %sLogListDataTable\\3a %d\\3a logEntryColumnCellEditor > div.ui-cell-editor-output" % (form_name, entity_name, row_index)
		first_line = new_text.splitlines()[0]
		WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
			EC.text_to_be_present_in_element((By.CSS_SELECTOR, output_selector), first_line))

	def _delete_log_on_item(self, form_name, entity_name, log_text, row_index=0, needs_toggler=True):
		"""Delete a log entry through its trash link and confirmation dialog."""
		if needs_toggler:
			self._expand_panel(form_name, '%sViewLogEntriesPanel' % entity_name)
		table_id = '%s:%sLogListDataTable' % (form_name, entity_name)
		self._click_using_javascript(self._wait_for_id(
			'%s:%d:%sLogDestroyButton' % (table_id, row_index, entity_name)))
		confirm = self._wait_for_visible_id('%s:%d:confirmYesDestroyLogEntryButton' % (table_id, row_index))
		self._click_using_javascript(confirm)
		first_line = log_text.splitlines()[0]
		WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
			lambda driver: first_line not in driver.find_element(By.ID, table_id).text)

	def _upload_attachment_to_log_on_item(self, form_name, entity_name, sample_file_name='AnlLogo.png', row_index=0, needs_toggler=True):
		"""Attach a file through the log upload dialog; Done saves the item."""
		if needs_toggler:
			self._expand_panel(form_name, '%sViewLogEntriesPanel' % entity_name)
		self._click_using_javascript(self._wait_for_id('%s:%sLogListDataTable:%d:%sLogUploadAttachmentButton'
			% (form_name, entity_name, row_index, entity_name)))
		dialog_xpath = '//*[contains(@id, "logAttachmentUploadDialog") and contains(@class, "ui-dialog")]'
		self._wait_for_visible_xpath(dialog_xpath)
		upload_input = self._find_by_xpath(dialog_xpath + '//input[@type="file"]')
		upload_input.send_keys(os.path.abspath('data/' + sample_file_name))
		self._click_using_javascript(self._wait_for_visible_xpath(
			dialog_xpath + '//button[contains(@class, "ui-fileupload-upload")]'))
		# PrimeFaces drops the pending file row once the upload listener has run.
		WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
			lambda driver: not driver.find_elements(By.XPATH, dialog_xpath + '//*[contains(@class, "ui-fileupload-row")]'))
		self._click_using_javascript(self._wait_for_visible_xpath(
			dialog_xpath + '//button[.//span[text()="Done"]]'))
		self._wait_for_invisible_by_xpath(dialog_xpath)

	def _add_document_property_to_item(self, form_name, entity_name, sample_file_name='test.csv',
									   property_type_name='Document (Upload)', needs_toggler=True):
		"""Add a document property and upload its file; the upload dialog saves the item."""
		if needs_toggler:
			self._expand_panel(form_name, '%sViewPropertiesPanel' % entity_name)

		self._wait_for_id_and_click('%s:%sPropertyAddButton' % (form_name, entity_name))
		self._select_property_type(form_name, entity_name, property_type_name)

		self._click_using_javascript(self._wait_for_visible_xpath(
			'//button[.//span[normalize-space()="Upload Document"]]'))
		dialog_xpath = '//*[@id="%s:propertyValueDocumentUploadDialog"]' % form_name
		self._wait_for_visible_xpath(dialog_xpath)
		self._find_by_xpath(dialog_xpath + '//input[@type="file"]').send_keys(os.path.abspath('data/' + sample_file_name))
		self._click_using_javascript(self._wait_for_visible_xpath(
			dialog_xpath + '//button[contains(@class, "ui-fileupload-upload")]'))
		# Upload completion runs a remote command that stores the file, saves the item and re-renders the form.
		self._wait_for_ui_idle()
		table_id = '%s:%sPropertyListDataTable' % (form_name, entity_name)
		WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
			lambda driver: property_type_name in driver.find_element(By.ID, table_id).text)

	def _add_markdown_property_to_item(self, form_name, entity_name, title, markdown_text, sample_file_name='AnlLogo.png',
									   property_type_name='Markdown Document', needs_toggler=True):
		"""Add a markdown property: title, content, one uploaded file reference, then Save (saves the item)."""
		if needs_toggler:
			self._expand_panel(form_name, '%sViewPropertiesPanel' % entity_name)

		self._wait_for_id_and_click('%s:%sPropertyAddButton' % (form_name, entity_name))
		self._select_property_type(form_name, entity_name, property_type_name)

		title_input = self._wait_for_visible_id('%s:mdTitle' % form_name)
		title_input.send_keys(title)
		self._wait_for_id_and_click('%s:addMdContentButton' % form_name)

		dialog_xpath = '//*[@id="%s:propertyValueMarkdownValueDialog"]' % form_name
		self._wait_for_visible_xpath(dialog_xpath)
		textarea_id = '%s:propertyValueMarkdownValueDialogEditTabView:markdownPropertyTextareaEdit' % form_name
		textarea = self._wait_for_visible_id(textarea_id)
		textarea.send_keys(markdown_text)

		# Simple auto upload; on completion portal.js appends the file's markdown reference to the textarea.
		self._find_by_xpath(dialog_xpath + '//input[@type="file"]').send_keys(os.path.abspath('data/' + sample_file_name))
		self._wait_for_ui_idle()
		WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
			lambda driver: len(driver.find_element(By.ID, textarea_id).get_attribute('value').strip()) > len(markdown_text.strip()))

		self._click_using_javascript(self._wait_for_visible_xpath(dialog_xpath + '//button[.//span[normalize-space()="Save"]]'))
		self._wait_for_ui_idle()
		table_id = '%s:%sPropertyListDataTable' % (form_name, entity_name)
		WebDriverWait(self.driver, CdbSeleniumModuleBase.WAIT_FOR_ELEMENT_TIMEOUT).until(
			lambda driver: title in driver.find_element(By.ID, table_id).text)

	def _select_property_type(self, form_name, entity_name, property_type_name):
		"""Pick a type in the single property select dialog (first category) and confirm with Done."""
		self._wait_for_visible_xpath("//*[@id='%s:filterViewItemCategorySelection']//li[1]" % form_name).click()
		if property_type_name is None:
			type_cell_xpath = "//tbody[@id='%s:%sPropertySelectDataTable_data']/tr[1]/td[4]" % (form_name, entity_name)
		else:
			type_cell_xpath = "//tbody[@id='%s:%sPropertySelectDataTable_data']//td[normalize-space()='%s']" % (
				form_name, entity_name, property_type_name)
		self._wait_for_xpath(type_cell_xpath)
		self._click_on_x_path_with_stale_protection(type_cell_xpath)
		self._click_on_id('%s:%sSinglePropertySelectDialogDoneButton' % (form_name, entity_name))

	def _export_list_to_xls(self, test, list_form_name, entity_type_name):
		"""List toolbar xls export (p:dataExporter); broke once on a POI mismatch."""
		self._wait_for_id_and_click('%s:%sExportXlsButton' % (list_form_name, entity_type_name))
		test.verify_file_downloaded('%sList.xls' % entity_type_name)

	def _add_property_to_item(self, test, form_name, entity_name, prop_value_text, needs_toggler=True,
							  property_type_name='Test Property'):
		if needs_toggler:
			self._expand_panel(form_name, '%sViewPropertiesPanel' % entity_name)

		add_btn_id = '%s:%sPropertyAddButton' % (form_name, entity_name)
		self._wait_for_id_and_click(add_btn_id)
		# By name: catalog also allows "Document (Upload)" in the same category, so row order isn't reliable.
		self._select_property_type(form_name, entity_name, property_type_name)

		property_value_input_id = "%s:freeFormTextValue" % form_name
		self._wait_for_id(property_value_input_id)
		self._type_in_id(property_value_input_id, prop_value_text)

		save_btn_id = "%s:%sSinglePropertyEditSaveButton" % (form_name, entity_name)
		self._click_on_id(save_btn_id)	

		self._wait_for_ui_idle()

		expected_value_box_id = "%s:%sPropertyListDataTable:0:propertyValueListObjectValueFreeFormOutputText" % (form_name, entity_name) 
		# The property list can re-render after the save, so re-find the cell if it goes stale.
		for attempt in range(self.CLICK_RETRY_COUNT):
			try:
				value_text = self._wait_for_id(expected_value_box_id).text
				break
			except StaleElementReferenceException:
				if attempt == self.CLICK_RETRY_COUNT - 1:
					raise
				time.sleep(self.CLICK_RETRY_DELAY)

		test.assertEqual(value_text, prop_value_text, msg='%s found but expected %s for new property value.' % (value_text, prop_value_text))

	def _open_property_edit_dialog(self, form_name, entity_name, row_index, needs_toggler):
		if needs_toggler:
			self._expand_panel(form_name, '%sViewPropertiesPanel' % entity_name)
		edit_id = '%s:%sPropertyListDataTable:%d:%sPropertyEditActionButton' % (
			form_name, entity_name, row_index, entity_name)
		self._wait_for_id_and_click(edit_id)
		self._wait_for_visible_id('%s:%sSinglePropertyEditDialog' % (form_name, entity_name))

	def _close_property_edit_dialog(self, form_name, entity_name, button_suffix):
		self._wait_for_id_and_click('%s:%sSinglePropertyEdit%s' % (form_name, entity_name, button_suffix))
		self._wait_for_invisible_by_id('%s:%sSinglePropertyEditDialog' % (form_name, entity_name))
		self._wait_for_invisible_loading_dialog()

	def _edit_property_value_on_item(self, form_name, entity_name, new_value, row_index=0, needs_toggler=True):
		"""Change a free-form property value through the property edit dialog."""
		self._open_property_edit_dialog(form_name, entity_name, row_index, needs_toggler)
		value_input = self._wait_for_visible_id('%s:freeFormTextValue' % form_name)
		value_input.clear()
		value_input.send_keys(new_value)
		self._close_property_edit_dialog(form_name, entity_name, 'SaveButton')

	def _delete_property_on_item(self, form_name, entity_name, row_index=0, needs_toggler=True):
		"""Delete a property through the property edit dialog."""
		self._open_property_edit_dialog(form_name, entity_name, row_index, needs_toggler)
		self._close_property_edit_dialog(form_name, entity_name, 'DeleteButton')

	def _add_image_to_item(self, form_name, entity_name, sample_file_name='AnlLogo.png', needs_toggler=True):
		if needs_toggler:
			self._expand_panel(form_name, '%sViewGalleryPanel' % entity_name)
		
		add_btn_id = "%s:%sPropertyAddImagesCommandButton" % (form_name, entity_name)
		self._wait_for_id_and_click(add_btn_id)
		
		upload_input_id = "%s:propertyValueMultipleImageFileUpload_input" % form_name
		upload_input = self._wait_for_id(upload_input_id)

		rel_path = 'data/' + sample_file_name
		abs_path = os.path.abspath(rel_path)
		upload_input.send_keys(abs_path)

		# Class-based: PF16 changed the button bar position inside the fileUpload.
		upload_btn_xpath = '//*[@id="%s:propertyValueMultipleImageFileUpload"]//button[contains(@class,"ui-fileupload-upload")]' % form_name
		self._wait_for_clickable_xpath(upload_btn_xpath)
		self._click_on_xpath(upload_btn_xpath)

		# Dialog hides itself once all files are uploaded.
		self._wait_for_invisible_by_id('%s:propertyValueMultipleImageUploadDialog' % form_name)
		self._wait_for_invisible_loading_dialog()


