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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.testfx.util.WaitForAsyncUtils.asyncFx;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.util.List;
import java.util.concurrent.TimeUnit;

import pcgen.system.LanguageBundle;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** Verifies the New Purchase Method dialog's buttons, validation, result and sizing. */
@ExtendWith(ApplicationExtension.class)
class NewPurchaseMethodDialogTest
{
	private Stage owner;
	private NewPurchaseMethodDialog dialog;

	@Start
	void start(Stage window)
	{
		owner = window;
		// Like the real Purchase Mode window, the owner has a scene; Dialog.initOwner requires it.
		owner.setScene(new Scene(new StackPane(), 200, 100));
		owner.show();
	}

	@BeforeEach
	void setUp() throws Exception
	{
		LanguageBundle.getString("in_Prefs_newPurchaseMethodTitle");
		dialog = asyncFx(() -> new NewPurchaseMethodDialog(owner)).get(15, TimeUnit.SECONDS);
	}

	@AfterEach
	void tearDown() throws Exception
	{
		asyncFx(() -> {
			for (Window window : Window.getWindows().stream().toList())
			{
				if (window != owner)
				{
					window.hide();
				}
			}
		}).get(15, TimeUnit.SECONDS);
	}

	@Test
	void dialog_should_notBeResizable()
	{
		assertFalse(dialog.isResizable(), "The small form must keep its size");
	}

	@Test
	void dialog_should_provideOkAndCancelButtons()
	{
		DialogPane pane = dialog.getDialogPane();
		assertTrue(pane.getButtonTypes().containsAll(List.of(ButtonType.OK, ButtonType.CANCEL)));
	}

	@Test
	void ok_should_returnTheTrimmedNameAndPoints() throws Exception
	{
		asyncFx(() -> {
			dialog.show();
			nameField().setText("  Heroic  ");
			pointsSpinner().getValueFactory().setValue(25);
			button(ButtonType.OK).fire();
		}).get(15, TimeUnit.SECONDS);

		assertFalse(dialog.isShowing(), "OK with a name closes the dialog");
		assertEquals(new NewPurchaseMethodDialog.Result("Heroic", 25), dialog.getResult());
	}

	@Test
	void cancel_should_returnNoResult() throws Exception
	{
		asyncFx(() -> {
			dialog.show();
			nameField().setText("Heroic");
			button(ButtonType.CANCEL).fire();
		}).get(15, TimeUnit.SECONDS);

		assertFalse(dialog.isShowing(), "Cancel closes the dialog");
		assertNull(dialog.getResult(), "Cancel returns no method");
	}

	@Test
	void okWithBlankName_should_keepTheDialogOpen() throws Exception
	{
		asyncFx(() -> {
			dialog.show();
			nameField().setText("   ");
		}).get(15, TimeUnit.SECONDS);
		// The validation error is a modal alert, so fire OK without waiting for it to return.
		Platform.runLater(() -> button(ButtonType.OK).fire());
		waitForFxEvents();

		boolean alertShown = asyncFx(() -> {
			boolean shown = false;
			for (Window window : Window.getWindows().stream().toList())
			{
				if (window != owner && window.getScene().getRoot() != dialog.getDialogPane())
				{
					shown = true;
					window.hide();
				}
			}
			return shown;
		}).get(15, TimeUnit.SECONDS);
		waitForFxEvents();

		assertTrue(alertShown, "A blank name must be reported");
		assertTrue(dialog.isShowing(), "A blank name must keep the dialog open");
		assertNull(dialog.getResult(), "A blank name produces no method");
	}

	private TextField nameField()
	{
		return (TextField) dialog.getDialogPane().lookup("#nameEdit");
	}

	@SuppressWarnings("unchecked")
	private Spinner<Integer> pointsSpinner()
	{
		return (Spinner<Integer>) dialog.getDialogPane().lookup("#pointsEdit");
	}

	private Button button(ButtonType type)
	{
		return (Button) dialog.getDialogPane().lookupButton(type);
	}
}
