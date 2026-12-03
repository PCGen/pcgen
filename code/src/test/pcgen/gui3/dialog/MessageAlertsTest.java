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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.testfx.util.WaitForAsyncUtils.asyncFx;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

import java.awt.Rectangle;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** Verifies the shared message popups for errors, warnings and information. */
@ExtendWith(ApplicationExtension.class)
class MessageAlertsTest
{
	private Stage stage;

	@Start
	void start(Stage startStage)
	{
		// An alert's owner must have a scene.
		startStage.setScene(new Scene(new StackPane()));
		stage = startStage;
	}

	@Test
	void create_should_showOnlyTheMessageWithoutAGenericHeader() throws Exception
	{
		Alert alert = asyncFx(() -> MessageAlerts.create(
				Alert.AlertType.ERROR, "PCGen", "Cannot raise stat above 18"))
				.get(15, TimeUnit.SECONDS);

		assertEquals(Alert.AlertType.ERROR, alert.getAlertType());
		assertEquals("PCGen", alert.getTitle());
		assertNull(alert.getHeaderText(), "The default 'Error' header repeats nothing useful");
		assertEquals("Cannot raise stat above 18", alert.getContentText());
		assertEquals(List.of(ButtonType.OK), alert.getButtonTypes());
	}

	@Test
	void create_should_belongToTheGivenWindow() throws Exception
	{
		Alert alert = asyncFx(() -> MessageAlerts.create(Alert.AlertType.WARNING, "PCGen", "Message", stage))
				.get(15, TimeUnit.SECONDS);

		assertSame(stage, alert.getOwner());
		assertNull(alert.getHeaderText());
	}

	@Test
	void centeredOver_should_centerOverTheSwingWindow() throws Exception
	{
		Rectangle owner = new Rectangle(100, 200, 800, 600);
		Alert alert = asyncFx(() -> MessageAlerts.centeredOver(Alert.AlertType.WARNING, "PCGen", "Message", owner))
				.get(15, TimeUnit.SECONDS);
		// Like PCGenFrame.showMessage: showAndWait blocks, so start it without waiting for it.
		Platform.runLater(alert::showAndWait);
		waitForFxEvents();

		double[] center = asyncFx(() -> {
			Window window = alert.getDialogPane().getScene().getWindow();
			double[] result = {window.getX() + window.getWidth() / 2, window.getY() + window.getHeight() / 2};
			alert.close();
			return result;
		}).get(15, TimeUnit.SECONDS);

		assertEquals(owner.getCenterX(), center[0], 1.0, "Horizontally centered on the Swing window");
		assertEquals(owner.getCenterY(), center[1], 1.0, "Vertically centered on the Swing window");
	}
}
