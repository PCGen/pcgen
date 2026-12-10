/*
 * Copyright 2019 (C) Eitan Adler <lists@eitanadler.com>
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.     See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */

package pcgen.gui3.dialog;

import java.io.File;
import java.nio.file.Path;
import java.util.Optional;

import pcgen.system.ConfigurationSettings;
import pcgen.system.LanguageBundle;
import pcgen.util.Logging;

import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.Region;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.SystemUtils;

public class OptionsPathDialogController
{
	private final OptionsPathDialogModel model = new OptionsPathDialogModel();

	@FXML
	private RadioButton pcgenDir;

	@FXML
	private RadioButton freedesktop;

	@FXML
	private RadioButton macUserDir;

	@FXML
	private TextField dirSelection;

	@FXML
	private Button selectButton;

	@FXML
	private Button okButton;

	@FXML
	private ToggleGroup directoryGroup;

	@FXML
	private RadioButton select;

	@FXML
	private Scene optionsPathDialogScene;

	@FXML
	void initialize()
	{
		model.directoryProperty().bindBidirectional(dirSelection.textProperty());
		// OK stores the directory as the settings path, so it stays disabled until one is chosen.
		okButton.disableProperty().bind(Bindings.createBooleanBinding(
				() -> StringUtils.isBlank(model.directoryProperty().getValue()), model.directoryProperty()));
		select.selectedProperty().addListener((
				(_, _, _) -> {
					dirSelection.setDisable(!select.isSelected());
					dirSelection.setEditable(select.isSelected());
					selectButton.setDisable(!select.isSelected());
				}));

		// macUserDir - macOS, freedesktop - Unix. setManaged mirrors setVisible to avoid an empty gap.
		macUserDir.setVisible(SystemUtils.IS_OS_MAC_OSX);
		macUserDir.setManaged(SystemUtils.IS_OS_MAC_OSX);
		freedesktop.setVisible(SystemUtils.IS_OS_UNIX);
		freedesktop.setManaged(SystemUtils.IS_OS_UNIX);

		// "PCGen Dir" stores settings under the install dir. If the folder isn't writable (Mac, .dmg), disable the option.
		if (!ConfigurationSettings.isInstallRootWritable())
		{
			pcgenDir.setDisable(true);
			pcgenDir.setText(pcgenDir.getText() + " (not writable)");
		}

		directoryGroup.selectedToggleProperty().addListener((observable, _, newValue)  -> {
			Logging.debugPrint("toggle changed " + observable);
			if (newValue.getUserData() != null)
			{
				String userData = (String) newValue.getUserData();
				Logging.debugPrint("user data is " + userData);
				String newDir = ConfigurationSettings.getSettingsDirFromFilePath(userData);
				model.directoryProperty().setValue(newDir);
			}
		});

		clampWindowToRootMinSize();
	}

	/**
	 * Applies the FXML root's min size to the Stage, since JavaFX enforces a node's minWidth/minHeight in layout only, not on the window.
	 */
	private void clampWindowToRootMinSize()
	{
		Region root = (Region) optionsPathDialogScene.getRoot();
		optionsPathDialogScene.windowProperty().addListener((_, _, window) -> {
			if (window instanceof Stage stage)
			{
				// Measure the decoration allowance in onShown, once the window and scene extents are final (both are NaN beforehand).
				stage.setOnShown(_ -> {
					double horizontalDecoration = stage.getWidth() - optionsPathDialogScene.getWidth();
					double verticalDecoration = stage.getHeight() - optionsPathDialogScene.getHeight();
					stage.setMinWidth(root.getMinWidth() + horizontalDecoration);
					stage.setMinHeight(root.getMinHeight() + verticalDecoration);
				});
			}
		});
	}

	@FXML
	private void onConfirm()
	{
		ConfigurationSettings.setSystemProperty(
				ConfigurationSettings.SETTINGS_FILES_PATH,
				model.directoryProperty().getValue()
		);
		optionsPathDialogScene.getWindow().hide();
	}

	@FXML
	private void doChooser()
	{
		DirectoryChooser directoryChooser = new DirectoryChooser();
		ConfigurationSettings.nearestExistingDir(model.directoryProperty().getValue())
				.map(Path::toFile)
				.ifPresent(directoryChooser::setInitialDirectory);

		File dir = directoryChooser.showDialog(optionsPathDialogScene.getWindow());

		if (dir == null)
		{
			return;
		}

		File[] contents = dir.listFiles();
		if (contents != null && contents.length > 0)
		{
			Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
			alert.initOwner(optionsPathDialogScene.getWindow());
			alert.setTitle(LanguageBundle.getString("in_optionsPathNotEmptyTitle")); //$NON-NLS-1$
			alert.setContentText(LanguageBundle.getFormattedString("in_optionsPathNotEmpty", //$NON-NLS-1$
				dir.getAbsolutePath()));
			Optional<ButtonType> buttonType = alert.showAndWait();
			if (buttonType.filter(type -> type == ButtonType.OK).isEmpty())
			{
				return;
			}
		}
		model.directoryProperty().setValue(dir.getAbsolutePath());
	}
}
