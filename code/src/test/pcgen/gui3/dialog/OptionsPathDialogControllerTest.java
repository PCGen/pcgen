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
package pcgen.gui3.dialog;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.testfx.util.WaitForAsyncUtils.asyncFx;

import java.util.concurrent.TimeUnit;

import pcgen.system.LanguageBundle;

import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;

/** Verifies that the options.ini location dialog cannot store a blank settings path. */
@ExtendWith(ApplicationExtension.class)
class OptionsPathDialogControllerTest
{
	private Scene scene;

	@BeforeEach
	void setUp() throws Exception
	{
		// getString initializes the bundle; getBundle alone returns null on a cold JVM.
		LanguageBundle.getString("in_optionsPathTitle");
		scene = asyncFx(() -> {
			FXMLLoader loader = new FXMLLoader(
					OptionsPathDialogController.class.getResource("OptionsPathDialog.fxml"),
					LanguageBundle.getBundle());
			return (Scene) loader.load();
		}).get(15, TimeUnit.SECONDS);
	}

	@Test
	void ok_should_beDisabledUntilADirectoryIsChosen() throws Exception
	{
		boolean disabled = asyncFx(() -> okButton().isDisabled()).get(15, TimeUnit.SECONDS);
		assertTrue(disabled, "No option is selected when the dialog opens");
	}

	@Test
	void ok_should_enableWhenAnOptionIsSelected() throws Exception
	{
		boolean disabled = asyncFx(() -> {
			homeDirOption().setSelected(true);
			return okButton().isDisabled();
		}).get(15, TimeUnit.SECONDS);
		assertFalse(disabled, "The home-directory option resolves to a directory");
	}

	@Test
	void ok_should_disableWhenTheCustomDirectoryIsCleared() throws Exception
	{
		TextField dirSelection = (TextField) scene.lookup("#dirSelection");
		boolean enabledWithText = asyncFx(() -> {
			((RadioButton) scene.lookup("#select")).setSelected(true);
			dirSelection.setText("/some/dir");
			return !okButton().isDisabled();
		}).get(15, TimeUnit.SECONDS);
		boolean disabledWhenBlank = asyncFx(() -> {
			dirSelection.setText("  ");
			return okButton().isDisabled();
		}).get(15, TimeUnit.SECONDS);

		assertTrue(enabledWithText, "A typed directory enables OK");
		assertTrue(disabledWhenBlank, "A blank directory disables OK again");
	}

	private Button okButton()
	{
		return (Button) scene.lookup("#okButton");
	}

	/** The home-directory radio has no fx:id, so find it by its user data. */
	private RadioButton homeDirOption()
	{
		return scene.getRoot().lookupAll(".radio-button").stream()
				.map(RadioButton.class::cast)
				.filter(radio -> "user".equals(radio.getUserData()))
				.findFirst()
				.orElseThrow();
	}
}
