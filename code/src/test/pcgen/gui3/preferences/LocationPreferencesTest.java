/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */
package pcgen.gui3.preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.testfx.util.WaitForAsyncUtils.asyncFx;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import pcgen.cdom.base.Constants;
import pcgen.system.ConfigurationSettings;
import pcgen.system.ConfigurationSettings.SettingsFilesPath;
import pcgen.system.LanguageBundle;
import pcgen.system.PCGenSettings;
import pcgen.system.PropertyContext;

import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.testfx.framework.junit5.ApplicationExtension;

/** Verifies the real location FXML bindings and directory preference persistence without a Swing display. */
@ExtendWith(ApplicationExtension.class)
class LocationPreferencesTest
{
	@TempDir
	Path directories;

	private FXMLLoader loader;
	private LocationPreferencesPanelController controller;
	private final Map<DirectoryPreference, String> previousPaths = new LinkedHashMap<>();
	private String previousBackupPreference;

	/** Identifies a directory field and its corresponding persisted preference. */
	private record DirectoryPreference(String fieldId, PropertyContext context, String key)
	{
	}

	@BeforeEach
	void setUp() throws Exception
	{
		var app = PCGenSettings.getInstance();
		var config = ConfigurationSettings.getInstance();
		remember("pcgenCharacterDir", app, PCGenSettings.PCG_SAVE_PATH);
		remember("pcgenPortraitsDir", app, PCGenSettings.CHAR_PORTRAITS_PATH);
		remember("pcgenBackupCharacterDir", app, PCGenSettings.BACKUP_PCG_PATH);
		remember("pcgenCustomDir", app, PCGenSettings.CUSTOM_DATA_DIR);
		remember("pcgenVendorDataDir", app, PCGenSettings.VENDOR_DATA_DIR);
		remember("pcgenHomebrewDataDir", app, PCGenSettings.HOMEBREW_DATA_DIR);
		remember("pcgenDataDir", config, ConfigurationSettings.PCC_FILES_DIR);
		remember("pcgenDocsDir", config, ConfigurationSettings.DOCS_DIR);
		remember("pcgenSystemDir", config, ConfigurationSettings.SYSTEMS_DIR);
		remember("pcgenOutputSheetDir", config, ConfigurationSettings.OUTPUT_SHEETS_DIR);
		remember("pcgenPreviewDir", config, ConfigurationSettings.PREVIEW_DIR);
		remember("pcgenFilesDir", config, ConfigurationSettings.SETTINGS_FILES_PATH);
		previousBackupPreference = PCGenSettings.OPTIONS_CONTEXT.getProperty(PCGenSettings.OPTION_CREATE_PCG_BACKUP);
		LanguageBundle.getString("in_Prefs_location");
		asyncFx(() -> {
			loader = new FXMLLoader(LocationPreferencesPanelController.class.getResource("LocationPreferencesPanel.fxml"),
				LanguageBundle.getBundle());
			loader.load();
			controller = loader.getController();
			return null;
		}).get();
	}

	@AfterEach
	void tearDown()
	{
		previousPaths.forEach((preference, value) -> preference.context().setProperty(preference.key(), value));
		PCGenSettings.OPTIONS_CONTEXT.setProperty(PCGenSettings.OPTION_CREATE_PCG_BACKUP, previousBackupPreference);
	}

	/** Preserves the association between each of the twelve directory fields and its stored path. */
	@Test
	void directoryFields_should_loadSaveAndResetTheirOwnPreferences() throws Exception
	{
		asyncFx(() -> {
			for (var preference : previousPaths.keySet())
			{
				preference.context().setProperty(preference.key(), pathFor(preference, "original"));
			}
			PCGenSettings.OPTIONS_CONTEXT.setBoolean(PCGenSettings.OPTION_CREATE_PCG_BACKUP, true);
			controller.reset();
			var backup = (CheckBox) loader.getNamespace().get("pcgenCreateBackupCharacter");
			assertTrue(backup.isSelected());
			for (var preference : previousPaths.keySet())
			{
				var field = (TextField) loader.getNamespace().get(preference.fieldId());
				assertEquals(pathFor(preference, "original"), field.getText(), preference.fieldId());
				field.setText(pathFor(preference, "edited"));
			}
			backup.setSelected(false);
			controller.apply();
			assertFalse(PCGenSettings.OPTIONS_CONTEXT.getBoolean(PCGenSettings.OPTION_CREATE_PCG_BACKUP));
			for (var preference : previousPaths.keySet())
			{
				assertEquals(pathFor(preference, "edited"), preference.context().getProperty(preference.key()),
					preference.fieldId());
				((TextField) loader.getNamespace().get(preference.fieldId())).clear();
			}
			backup.setSelected(true);
			controller.reset();
			assertFalse(backup.isSelected());
			for (var preference : previousPaths.keySet())
			{
				assertEquals(pathFor(preference, "edited"),
					((TextField) loader.getNamespace().get(preference.fieldId())).getText(), preference.fieldId());
			}
		}).get();
	}

	/** Preserves each saved location convention through applying and reopening the preferences. */
	@ParameterizedTest
	@CsvSource({"pcgen, pcgenFilesDirRadio", "user, usersFilesDirRadio", "mac_user, usersFilesDirRadio",
		"FD_USER, usersFilesDirRadio", "custom, selectFilesDirRadio"})
	void settingsChoice_should_roundTripTheSavedLocation(String savedLocation, String selectedId) throws Exception
	{
		ConfigurationSettings.setSystemProperty(ConfigurationSettings.SETTINGS_FILES_PATH, savedLocation);
		asyncFx(() -> {
			controller.reset();
			assertTrue(((RadioButton) loader.getNamespace().get(selectedId)).isSelected());
			assertEquals(ConfigurationSettings.getSettingsDir(),
				((TextField) loader.getNamespace().get("pcgenFilesDir")).getText());
			assertEquals(!savedLocation.equals("custom"),
				((Button) loader.getNamespace().get("pcgenFilesDirButton")).isDisabled());
			controller.apply();
			assertEquals(savedLocation, ConfigurationSettings.getSystemProperty(ConfigurationSettings.SETTINGS_FILES_PATH));
			controller.reset();
			assertTrue(((RadioButton) loader.getNamespace().get(selectedId)).isSelected());
			assertEquals(savedLocation.equals("custom"),
				((TextField) loader.getNamespace().get("pcgenFilesDir")).isEditable());
		}).get();
	}

	/** Choosing the home location stores the current platform's convention, including XDG on Linux. */
	@Test
	void settingsChoice_should_saveThePlatformDefaultWhenHomeIsSelected() throws Exception
	{
		asyncFx(() -> {
			((RadioButton) loader.getNamespace().get("usersFilesDirRadio")).fire();
			controller.apply();
			assertEquals(ConfigurationSettings.getDefaultSettingsFilesPath(),
				ConfigurationSettings.getSystemProperty(ConfigurationSettings.SETTINGS_FILES_PATH));
			controller.reset();
			assertTrue(((RadioButton) loader.getNamespace().get("usersFilesDirRadio")).isSelected());
			assertEquals(ConfigurationSettings.getUserSettingsDirFromFilePath(),
				((TextField) loader.getNamespace().get("pcgenFilesDir")).getText());
		}).get();
	}

	/** Displaying a default location does not save settings before the user applies the form. */
	@ParameterizedTest
	@NullAndEmptySource
	void reset_should_leaveAnUnconfiguredSettingsLocationUnchanged(String savedLocation) throws Exception
	{
		ConfigurationSettings.setSystemProperty(ConfigurationSettings.SETTINGS_FILES_PATH, savedLocation);
		asyncFx(controller::reset).get();
		assertEquals(savedLocation, ConfigurationSettings.getSystemProperty(ConfigurationSettings.SETTINGS_FILES_PATH));
	}

	/** Exercises the FXML radio actions and their binding to the settings directory browse button. */
	@Test
	void settingsChoices_should_updateThePathAndBrowseAvailability() throws Exception
	{
		asyncFx(() -> {
			var settings = (TextField) loader.getNamespace().get("pcgenFilesDir");
			var browse = (Button) loader.getNamespace().get("pcgenFilesDirButton");
			var program = (RadioButton) loader.getNamespace().get("pcgenFilesDirRadio");
			assertEquals(LanguageBundle.getFormattedString("in_Prefs_progDir", Constants.APPLICATION_NAME),
				program.getText());
			program.fire();
			assertEquals(SettingsFilesPath.pcgen.getSettingsDir(), settings.getText());
			assertTrue(browse.isDisabled());
			((RadioButton) loader.getNamespace().get("usersFilesDirRadio")).fire();
			assertEquals(ConfigurationSettings.getUserSettingsDirFromFilePath(), settings.getText());
			assertTrue(browse.isDisabled());
			((RadioButton) loader.getNamespace().get("selectFilesDirRadio")).fire();
			assertEquals("", settings.getText());
			assertFalse(browse.isDisabled());
		}).get();
	}

	/** Each FXML browse action opens at its edited directory and updates only its own field. */
	@ParameterizedTest
	@CsvSource({
		"pcgenCharacterDir, in_Prefs_pcgenCharacterDirTitle",
		"pcgenBackupCharacterDir, in_Prefs_pcgenBackupCharacterDirTitle",
		"pcgenPortraitsDir, in_Prefs_pcgenPortraitDirTitle",
		"pcgenCustomDir, in_Prefs_pcgenCustomDirTitle",
		"pcgenVendorDataDir, in_Prefs_pcgenVendorDataDirTitle",
		"pcgenHomebrewDataDir, in_Prefs_pcgenHomebrewDataDirTitle",
		"pcgenDataDir, in_Prefs_pcgenDataDirTitle",
		"pcgenDocsDir, in_Prefs_pcgenDocsDirTitle",
		"pcgenSystemDir, in_Prefs_pcgenSystemDirTitle",
		"pcgenFilesDir, in_Prefs_pcgenFilesDirTitle",
		"pcgenOutputSheetDir, in_Prefs_pcgenOutputSheetDirTitle",
		"pcgenPreviewDir, in_Prefs_pcgenPreviewDirTitle"})
	void browse_should_useTheEditedPathAndUpdateItsField(String fieldId, String titleKey) throws Exception
	{
		var edited = Files.createDirectory(directories.resolve("edited")).toFile();
		var selected = Files.createDirectory(directories.resolve("selected")).toFile();
		asyncFx(() -> {
			((RadioButton) loader.getNamespace().get("selectFilesDirRadio")).fire();
			for (var preference : previousPaths.keySet())
			{
				((TextField) loader.getNamespace().get(preference.fieldId())).setText("pending-" + preference.fieldId());
			}
			((TextField) loader.getNamespace().get(fieldId)).setText(edited.toString());
			controller.setChooser((dialog, owner) -> {
				assertEquals(edited, dialog.getInitialDirectory());
				assertEquals(LanguageBundle.getString(titleKey), dialog.getTitle());
				return selected;
			});
			((Button) loader.getNamespace().get(fieldId + "Button")).fire();
			for (var preference : previousPaths.keySet())
			{
				String expected = preference.fieldId().equals(fieldId) ? selected.toString() : "pending-" + preference.fieldId();
				assertEquals(expected, ((TextField) loader.getNamespace().get(preference.fieldId())).getText());
			}
		}).get();
	}

	/** Browsing falls back to an existing parent, while canceling preserves the exact edited path. */
	@ParameterizedTest
	@ValueSource(strings = {"existing", "missing", "missing/nested", "file.lst", ""})
	void browse_should_preserveEditsWhenCanceled(String directory) throws Exception
	{
		var existing = Files.createDirectory(directories.resolve("existing")).toFile();
		Files.writeString(directories.resolve("file.lst"), "not a directory");
		String edited = directory.isEmpty() ? "" : directories.resolve(directory).toString();
		var initialDirectory = switch (directory)
		{
			case "existing" -> existing;
			case "" -> null;
			default -> directories.toFile();
		};
		AtomicInteger choices = new AtomicInteger();
		asyncFx(() -> {
			var field = (TextField) loader.getNamespace().get("pcgenCharacterDir");
			field.setText(edited);
			controller.setChooser((dialog, owner) -> {
				choices.incrementAndGet();
				assertEquals(initialDirectory, dialog.getInitialDirectory());
				return null;
			});
			((Button) loader.getNamespace().get("pcgenCharacterDirButton")).fire();
			assertEquals(1, choices.get());
			assertEquals(edited, field.getText());
		}).get();
	}

	/** Saves the exact prior property value, including absence, for restoration after each scenario. */
	private void remember(String fieldId, PropertyContext context, String key)
	{
		previousPaths.put(new DirectoryPreference(fieldId, context, key), context.getProperty(key));
	}

	/** Supplies distinct absolute paths so swapped field mappings cannot pass a round trip. */
	private String pathFor(DirectoryPreference preference, String version)
	{
		return directories.resolve(version).resolve(preference.fieldId()).toString();
	}
}
