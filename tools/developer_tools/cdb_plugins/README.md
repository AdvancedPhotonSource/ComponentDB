# CDB Plugins

This directory contains the tooling, templates, and bundled plugin sources used to extend the ComponentDB Java web portal (and the legacy Python web service).

Plugins are **compile-time/deploy-time extensions**: deploying a plugin copies its source files into the portal and web service source trees (into gitignored directories) and generates the Java registration class and Facelets (`.xhtml`) aggregator includes before the application WAR is built.

---

## Directory Layout

```text
tools/developer_tools/cdb_plugins/
├── deploy_plugin.py                  # Interactive CLI to deploy plugin(s) into the source tree
├── list_plugin.py                    # List stored vs. deployed status of all plugins
├── remove_plugin.py                  # Interactive CLI to remove deployed plugin(s) from the source tree
├── save_plugin.py                    # Copy changes from deployed source paths back into plugin storage
├── update_plugin_generated_files.py  # Regenerate PluginRegistrar.java, XHTML aggregators, and configs
├── pluginTemplates/                  # Templates used by update_plugin_generated_files.py
│   ├── PluginRegistrar.java
│   └── xhtml_template.xhtml
├── utilities/                        # Python implementation of the plugin manager and parsers
└── plugins/                          # Bundled plugin sources
    └── <pluginName>/
        ├── java/                     # Java classes & <pluginName>.properties
        ├── xhtml/                    # JSF Facelets fragments organized by hook path
        └── python/                   # Legacy Python web service routes & <pluginName>.cfg (optional)
```

### Storage vs. Deployed Paths

Plugin sources can be stored in `$CDB_ROOT_DIR/tools/developer_tools/cdb_plugins/plugins/<pluginName>` (default) or `$CDB_INSTALL_DIR/plugins/<pluginName>`. When deployed, files are copied to the following gitignored locations in the checkout:

| Component | Stored Path (`plugins/<pluginName>/...`) | Deployed Path (`$CDB_ROOT_DIR/...`) |
| :--- | :--- | :--- |
| **Java** | `java/` | `src/java/CdbWebPortal/src/java/gov/anl/aps/cdb/portal/plugins/support/<pluginName>/` |
| **XHTML** | `xhtml/` | `src/java/CdbWebPortal/web/views/plugins/private/<pluginName>/` |
| **Python** *(legacy)* | `python/` | `src/python/cdb/cdb_web_service/plugins/<pluginName>/` |
| **Config** | `java/*.properties`, `python/*.cfg` | Persisted per DB in `$CDB_INSTALL_DIR/etc/plugins-<db_name>/<pluginName>/` and copied into the deployed Java/Python path |

---

## How Portal Integration Works

When plugins are deployed (or when `update_plugin_generated_files.py` runs during build/config), the tooling performs three steps:

1. **Generates `PluginRegistrar.java`** (`src/java/CdbWebPortal/src/java/gov/anl/aps/cdb/portal/plugins/support/PluginRegistrar.java`):
   - Scans every deployed plugin's `java/` directory for top-level files ending in `PluginManager.java`.
   - Imports each `*PluginManager` class from `gov.anl.aps.cdb.portal.plugins.support.<pluginName>` and emits `cdbPluginManager.registerPlugin(new <ClassName>());` inside `PluginRegistrar.registerPlugins(CdbPluginManager)`.
   - At runtime, the session-scoped `@Named("cdbPluginManager")` (`CdbPluginManager`) calls `PluginRegistrar.registerPlugins(this)` in its constructor.
2. **Generates XHTML Aggregator Files** (`src/java/CdbWebPortal/web/views/plugins/private/*.xhtml`):
   - Checks each deployed plugin's `xhtml/` directory for known hook file paths.
   - Generates 25 aggregator `.xhtml` files in `web/views/plugins/private/` containing `<ui:include src="<pluginName>/<hook_path>"/>` for every plugin that provides that hook. Core portal views statically `<ui:include>` these aggregator files.
3. **Prompts and Persists Plugin Configuration**:
   - Scans deployed `java/` for `*.properties` and `python/` for `*.cfg`.
   - If `$CDB_INSTALL_DIR/etc/plugins-<cdb_db_name>/<pluginName>/<file>` does not exist, interactively prompts for each `key=defaultValue` entry, saves the result under `etc/plugins-<cdb_db_name>/`, and copies it over the deployed config file.

---

## Java Integration & Hooks

All Java files in `plugins/<pluginName>/java/` must declare package:

```java
package gov.anl.aps.cdb.portal.plugins.support.<pluginName>;
```

*(Subpackages such as `...<pluginName>.api` or `...<pluginName>.objects` are also copied as part of the directory tree.)*

### 1. `PluginManagerBase` (`*PluginManager.java`)

Every Java plugin has at least one class named `<Name>PluginManager` extending `gov.anl.aps.cdb.portal.plugins.PluginManagerBase`. Multiple `*PluginManager.java` classes in a single plugin are supported (for example, when one plugin registers several property type handlers, as in `traveler` and `docManagament`).

Key methods on `PluginManagerBase` to use or override:

| Method | Purpose |
| :--- | :--- |
| `PropertyTypeHandlerInterface getPluginPropertyTypeHandler()` | Return the plugin's `PropertyTypeHandlerInterface` instance (lazy-initialized on `this.propertyTypeHandler`), or `null` if the plugin does not define a property type handler. |
| `void performInfoActionLoad(PropertyValue propertyValue)` | Called when a user clicks the info action button on a property value whose handler belongs to this plugin. Default implementation executes `SessionUtility.executeRemoteCommand(propertyValue.getInfoActionCommand())`. Override to load server-side state before invoking `super.performInfoActionLoad(propertyValue)` or triggering a remote command. |
| `boolean pluginHasCatalogMultiEditExtras()` | Override to return `true` to render the **Extras** accordion tab on the Catalog Create/Edit Multiple pages (`#{cdbPluginManager.displayMultiEditExtrasCatalog}`). |
| `boolean pluginHasInventoryMultiEditExtras()` | Override to return `true` to render the **Extras** accordion tab on the Inventory and Cable Inventory Create/Edit Multiple pages (`#{cdbPluginManager.displayMultiEditExtrasInventory}`). |
| `String getPluginName()` | Derived automatically by stripping `PluginManager` from the class name and lowercasing the first character (e.g., `OrgLinksPluginManager` → `"orgLinks"`). Used by `#{cdbPluginManager.getPluginManagerByName('<pluginName>')}`. |
| `static Properties getDefaultPropertiesForPlugin(String pluginName)` | Loads `gov/anl/aps/cdb/portal/plugins/support/<pluginName>/<pluginName>.properties` from the classpath. |

### 2. Custom Property Type Handlers (`PropertyTypeHandlerInterface`)

Plugins frequently integrate with external systems by providing custom property type handlers extending `gov.anl.aps.cdb.portal.model.jsf.handlers.AbstractPropertyTypeHandler` (which implements `PropertyTypeHandlerInterface`).

- **Auto-discovery in the UI**: `PropertyTypeHandlerFactory` queries `CdbPluginManager` when resolving handlers by name, and `PropertyTypeHandlerController.getAllPossiblePropertyTypeHandlersForNewPropertyType()` automatically lists any registered plugin handler names not yet in the database so administrators can select them when creating a new Property Type.
- **Common constructor pattern**:
  ```java
  public class MyPluginPropertyTypeHandler extends AbstractPropertyTypeHandler {
      public static final String HANDLER_NAME = "My Plugin Link";

      public MyPluginPropertyTypeHandler() {
          super(HANDLER_NAME, DisplayType.GENERATED_HTTP_LINK);
      }
  }
  ```
- **Supported `DisplayType` values** (`gov.anl.aps.cdb.portal.constants.DisplayType`):
  - `FREE_FORM_TEXT`, `SELECTED_TEXT`, `HTTP_LINK`, `IMAGE`, `DOCUMENT`, `BOOLEAN`, `DATE`, `TABLE_RECORD_REFERENCE`, `MARKDOWN`
  - `GENERATED_HTTP_LINK` — Handler computes a dynamic URL in `setTargetValue(...)` and label in `setDisplayValue(...)` from the stored raw ID/value.
  - `INFO_ACTION` — Renders an info button/link that triggers `PropertyValueInfoActionBean.loadInfoActionForLoadedPropertyValue()` → `PluginManagerBase.performInfoActionLoad(propertyValue)` and runs the JS command set via `setInfoActionCommand(...)`.
  - `FILE_DOWNLOAD` / `GENERATED_HTTP_LINK_FILE_DOWNLOAD` — Streams content from `fileDownloadActionCommand(PropertyValue)`.
- **Key `AbstractPropertyTypeHandler` methods to override**:
  - `setDisplayValue(PropertyValue)` & `setDisplayValue(PropertyValueHistory)` — Transform the stored value into a user-facing label.
  - `setTargetValue(PropertyValue)` & `setTargetValue(PropertyValueHistory)` — Generate an external URL (`propertyValue.setTargetValue(url)`).
  - `setInfoActionCommand(PropertyValue)` & `setInfoActionCommand(PropertyValueHistory)` — Set the client-side JS/remoteCommand name to execute when an `INFO_ACTION` dialog is requested.
  - `String getPropertyEditPage()` — Return a unique identifier string (e.g., `"myPluginPropertyValueEditPanel"`) to replace the default property value input with a custom XHTML fragment in `propertyValue/editObjectValues.xhtml` and `propertyValue/editObjectSupport.xhtml`.
  - `String getEditActionOncomplete()`, `String getEditActionIcon()`, `Boolean getDisplayEditActionButton()` — Customize the action-column edit button on property tables.
  - `StreamedContent fileDownloadActionCommand(PropertyValue)` — Return a PrimeFaces `StreamedContent` for downloadable property values.
  - `boolean isPropertyCloneable()` / `boolean isPropertyCloneable(Domain)` — Control whether properties using this handler are copied when cloning an item.
  - `List<String> getRequiredMetadataKeys()` — Specify required property metadata keys.

### 3. CDI Beans and Domain Controller Extensions

Because plugin Java files are compiled directly into the `CdbWebPortal` WAR, plugins can define standard Jakarta CDI/JSF managed beans:

- **Standalone Beans**: Annotate classes with `@Named` and `@SessionScoped` (or `@ViewScoped`) to back plugin XHTML views and dialogs (e.g., `PdmLinkDrawingBean`, `DocManagamentBean`, `OpenNMSBean`).
- **Item Controller Extensions (`ItemControllerExtensionHelper`)**: To attach state and lifecycle hooks to core item domain controllers (such as resetting state when the current item or multi-edit selection changes), extend `gov.anl.aps.cdb.portal.controllers.ItemControllerExtensionHelper`:
  ```java
  @Named("itemMyPluginDomainCatalogController")
  @SessionScoped
  public class ItemMyPluginDomainCatalogController extends ItemControllerExtensionHelper implements Serializable {
      @PostConstruct
      public void init() {
          getItemController().subscribeResetVariablesForCurrent(this);
          if (getItemController().getItemMultiEditController() != null) {
              getItemController().getItemMultiEditController().subscribeResetForMultiEdit(this);
          }
      }

      @Override
      protected ItemController getItemController() {
          return ItemDomainCatalogController.getInstance();
      }

      @Override
      public void resetExtensionVariablesForCurrent() { /* ... */ }

      @Override
      public void resetExtensionVariablesForMultiEdit() { /* ... */ }
  }
  ```

---

## XHTML UI Hooks

Place Facelets compositions (`<ui:composition>`) at the following paths under `plugins/<pluginName>/xhtml/` to inject UI into the portal. You may also place reusable helper fragments under `xhtml/support/` (or any custom subdirectory) and `<ui:include>` them from the hook files.

### About Page Hooks

| Plugin File (`xhtml/...`) | Generated Aggregator (`views/plugins/private/...`) | Portal Location |
| :--- | :--- | :--- |
| `about/links.xhtml` | `aboutPagePluginLinks.xhtml` | Added inside the **Quick Links** section on `views/about.xhtml`. |
| `about/dialogs.xhtml` | `aboutPagePluginDialogs.xhtml` | Included outside the Quick Links form on `views/about.xhtml` for pop-up dialogs opened by `about/links.xhtml`. |

### Property Value Hooks

| Plugin File (`xhtml/...`) | Generated Aggregator (`views/plugins/private/...`) | Portal Location & Usage |
| :--- | :--- | :--- |
| `propertyValue/infoActionDialogs.xhtml` | `propertyInfoActionDialogs.xhtml` | Included on entity property views (`domainEntityPropertyInfoActionDialogs.xhtml`). Holds `<p:dialog>` and `<p:remoteCommand>` elements triggered by `INFO_ACTION` handlers. |
| `propertyValue/editObjectValues.xhtml` | `propertyEditObjectValues.xhtml` | Included inside the property value editor cell (`propertyValueEditObjectValue.xhtml`) when `propertyValueController.getPropertyEditPage(propertyValueObject) != null`. Guard your fragment with `rendered="#{propertyValueController.getPropertyEditPage(propertyValueObject) == 'yourEditPageKey'}"`. |
| `propertyValue/editObjectSupport.xhtml` | `propertyEditObjectSupport.xhtml` | Included alongside single-property edit panels (`propertyValueEditObjectValueSupport.xhtml`) when `getPropertyEditPage(...) != null`. Used for dialogs/remoteCommands supporting custom single-property editing. |
| `propertyValue/editListSupport.xhtml` | `propertyEditListSupport.xhtml` | Included on property list edit views (`propertyValueEditListSupport.xhtml`) for dialogs supporting table-based property editing. |

### Item List Hooks

| Plugin File (`xhtml/...`) | Generated Aggregator (`views/plugins/private/...`) | Portal Location |
| :--- | :--- | :--- |
| `item/domainCatalogListButtons.xhtml` | `itemDomainCatalogListActionButtons.xhtml` | Action button bar on the Catalog list page (`itemDomainCatalogListActionButtons.xhtml`, next to the **Add** button; `#{displayAddButton}` is in scope). |
| `item/domainCatalogListDialogs.xhtml` | `itemDomainCatalogListDialogs.xhtml` | Dialog section of the Catalog list page (`views/itemDomainCatalog/list.xhtml`). |

### Item Details View Section Hooks

Each file below is injected into the `additonalPluginSections` region (right-hand column, below Properties) on the corresponding item domain detail view (and Machine Design dual-column detail panel):

| Plugin File (`xhtml/itemDetailsViewSections/...`) | Generated Aggregator (`views/plugins/private/...`) | Target Domain View |
| :--- | :--- | :--- |
| `catalogSections.xhtml` | `catalogDetailsViewSections.xhtml` | Component Catalog (`views/itemDomainCatalog/view.xhtml`) |
| `inventorySections.xhtml` | `inventoryDetailsViewSections.xhtml` | Component Inventory (`views/itemDomainInventory/view.xhtml`) |
| `cableCatalogSections.xhtml` | `cableCatalogDetailsViewSections.xhtml` | Cable Catalog (`views/itemDomainCableCatalog/view.xhtml`) |
| `cableInventorySections.xhtml` | `cableInventoryDetailsViewSections.xhtml` | Cable Inventory (`views/itemDomainCableInventory/view.xhtml`) |
| `itemMachineDesignSections.xhtml` | `itemMachineDesignDetailsViewSections.xhtml` | Machine Design view & split tree/detail view |
| `itemMachineDesignInventorySections.xhtml` | `itemMachineDesignInventoryDetailsViewSections.xhtml` | Preassembled Machine Elements (Machine Design Inventory) view & split view |
| `itemMachineDesignDeletedItemsSections.xhtml` | `itemMachineDesignDeletedItemsDetailsViewSections.xhtml` | Deleted Machine Design Items view & split view |
| `appSections.xhtml` | `appDetailsViewSections.xhtml` | App domain view (`views/itemDomainApp/view.xhtml`) |

### Multi-Edit (Create / Edit Multiple Items) Hooks

Multi-edit hooks allow plugins to add toggleable columns and batch-apply dialogs to the **Create Multiple** and **Edit Multiple** pages for **Catalog**, **Inventory**, and **Cable Inventory** items.

> **Prerequisite:** Override `pluginHasCatalogMultiEditExtras()` and/or `pluginHasInventoryMultiEditExtras()` to return `true` in your `*PluginManager` class so the **Extras** accordion tab is rendered.

| Plugin File (`xhtml/itemMultiEdit/...`) | Generated Aggregator (`views/plugins/private/...`) | Purpose |
| :--- | :--- | :--- |
| `catalogConfiguration.xhtml`<br>`inventoryConfiguration.xhtml`<br>`cableInventoryConfiguration.xhtml` | `catalogMultiEditConfigurations.xhtml`<br>`inventoryMultiEditConfigurations.xhtml`<br>`cableInventoryMultiEditConfigurations.xhtml` | Checkboxes/controls inside the **Extras** tab (`<p:panelGrid columns="2">`). Call `onchange="onUpdateOptionsChange()"` to refresh the editable data table when toggled. |
| `catalogEditableListObject.xhtml`<br>`inventoryEditableListObject.xhtml`<br>`cableInventoryEditableListObject.xhtml` | `catalogMultiEditEditableListObjects.xhtml`<br>`inventoryMultiEditEditableListObjects.xhtml`<br>`cableInventoryMultiEditEditableListObjects.xhtml` | `<p:column>` definitions added to the multi-edit `<p:dataTable>` (`itemObject` is the row variable). |
| `catalogEditableListSupport.xhtml`<br>`inventoryEditableListSupport.xhtml`<br>`cableInventoryEditableListSupport.xhtml` | `catalogMultiEditEditableListSupports.xhtml`<br>`inventoryMultiEditEditableListSupports.xhtml`<br>`cableInventoryMultiEditEditableListSupports.xhtml` | Supporting `<p:dialog>` and `<p:remoteCommand>` includes placed outside the multi-edit data table. |

---

## Legacy Python Web Service Hooks (Optional)

While new backend features belong in the Java portal/REST layer, plugins can also register routes in the legacy CherryPy web service (`src/python/cdb/`):

- Place Python package files under `plugins/<pluginName>/python/` (including `__init__.py` and optional `<pluginName>.cfg`).
- Define `routeDescriptor.py` containing a `RouteDescriptor` class with `@classmethod def getRoutes(cls)` returning a list of CherryPy route dictionaries. `CdbPluginRouteMapper` dynamically imports `cdb.cdb_web_service.plugins.<pluginName>.routeDescriptor.RouteDescriptor.getRoutes()` at service startup.

---

## Development Process & CLI Workflow

All plugin scripts require the CDB environment to be loaded first:

```sh
source setup.sh
```

### 1. Creating a New Plugin

You can create a new plugin either **directly inside the portal project** (e.g. from NetBeans) and then export it with `save_plugin.py`, or **in the plugin storage directory** and deploy it with `deploy_plugin.py`.

#### Option A: Create Directly in the Portal (Recommended for IDE Development)

`PluginManager` discovers plugins from both the deployed portal directories and the storage directory (`list_plugin.py` shows `d` for deployed-only plugins even before they have been saved to storage).

1. Create your plugin directories directly in the portal checkout:
   - **Java**: `src/java/CdbWebPortal/src/java/gov/anl/aps/cdb/portal/plugins/support/<pluginName>/` (package `gov.anl.aps.cdb.portal.plugins.support.<pluginName>`)
   - **XHTML**: `src/java/CdbWebPortal/web/views/plugins/private/<pluginName>/`
   - **Python** *(optional)*: `src/python/cdb/cdb_web_service/plugins/<pluginName>/`
2. Add `<PluginName>PluginManager.java` extending `PluginManagerBase`, along with any `PropertyTypeHandler`, CDI beans, `<pluginName>.properties`, and `xhtml/` hook files.
3. Run the generator script to wire your new `*PluginManager` into `PluginRegistrar.java` and include your XHTML hooks in the aggregator files:
   ```sh
   ./tools/developer_tools/cdb_plugins/update_plugin_generated_files.py cdb 0
   ```
4. Build, deploy, and test in NetBeans.
5. When ready to persist the new plugin to `tools/developer_tools/cdb_plugins/plugins/<pluginName>/`, run:
   ```sh
   ./tools/developer_tools/cdb_plugins/save_plugin.py
   ```
   *(Note: If you added a `.properties` or `.cfg` file in the portal with local credentials/URLs, sanitize it in `tools/developer_tools/cdb_plugins/plugins/<pluginName>/` after the first save so only template defaults are committed; subsequent runs of `save_plugin.py` automatically preserve the stored template.)*

#### Option B: Create in Plugin Storage First

1. Create a directory under `tools/developer_tools/cdb_plugins/plugins/<pluginName>/` with `java/` and/or `xhtml/` subdirectories.
2. Add `<PluginName>PluginManager.java` in `java/` under package `gov.anl.aps.cdb.portal.plugins.support.<pluginName>` extending `PluginManagerBase`.
3. If the plugin requires external configuration (URLs, credentials, etc.), add `java/<pluginName>.properties` with default/placeholder values (`key=value` and `# comments`) and load it via `getDefaultPropertiesForPlugin("<pluginName>")`.
4. Add any `PropertyTypeHandler`, CDI beans, and `xhtml/` hook files needed, then deploy the plugin (see below).

### 2. Deploying a Plugin into the Source Tree

From the repository root, run:

```sh
make deploy-cdb-plugin          # targets production 'cdb' config (etc/plugins-cdb/)
# or for the dev database/domain:
make deploy-cdb-plugin-dev      # targets 'cdb_dev' config (etc/plugins-cdb_dev/)
```

Or invoke `./tools/developer_tools/cdb_plugins/deploy_plugin.py [cdb_db_name]` directly:

1. Select the plugin storage directory (`0` for `tools/developer_tools/cdb_plugins/plugins`, `1` for `$CDB_INSTALL_DIR/plugins`, or `2` for a custom path).
2. Select the plugin number to deploy (or press Enter for `All`).
3. If the plugin includes a `.properties` or `.cfg` file and no saved configuration exists under `$CDB_INSTALL_DIR/etc/plugins-<db_name>/<pluginName>/`, answer the interactive configuration prompts.
4. Rebuild and redeploy `CdbWebPortal` (e.g. from NetBeans) so the newly copied Java classes and XHTML files are compiled into the WAR.

### 3. Iterative Development & Saving Changes (`save_plugin.py`)

When developing inside NetBeans, you will typically edit the **deployed** files directly inside the portal project:
- Java: `src/java/CdbWebPortal/src/java/gov/anl/aps/cdb/portal/plugins/support/<pluginName>/`
- XHTML: `src/java/CdbWebPortal/web/views/plugins/private/<pluginName>/`

Because those deployed directories are gitignored, you **must save your changes back** to the tracked plugin storage directory before committing:

```sh
./tools/developer_tools/cdb_plugins/save_plugin.py
```

`save_plugin.py` copies the deployed `java/`, `xhtml/`, and `python/` directories back into `tools/developer_tools/cdb_plugins/plugins/<pluginName>/` while automatically backing up and restoring the default `.properties`/`.cfg` templates so local secrets or host-specific URLs are not accidentally committed.

> **Tip:** If you add a new `*PluginManager.java` class or add a new XHTML hook file directly in the deployed directory while developing, run:
> ```sh
> ./tools/developer_tools/cdb_plugins/update_plugin_generated_files.py cdb 0
> ```
> to regenerate `PluginRegistrar.java` and the XHTML aggregator files without overwriting your deployed configuration files.

### 4. Listing and Removing Plugins

- **List plugins and their status** (`s` = stored, `d` = deployed):
  ```sh
  ./tools/developer_tools/cdb_plugins/list_plugin.py
  ```
- **Remove a deployed plugin** from the portal source tree and regenerate `PluginRegistrar.java` and XHTML aggregators:
  ```sh
  ./tools/developer_tools/cdb_plugins/remove_plugin.py
  ```
