/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 * Distributed under the GNU Lesser General Public License, version 2.1 or later.
 */
package pcgen.gui2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.testfx.util.WaitForAsyncUtils.asyncFx;

import java.awt.Rectangle;
import java.util.concurrent.TimeUnit;

import javafx.scene.control.Alert;
import javafx.stage.Stage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

/** Verifies the message popups that {@link PCGenFrame} shows for errors, warnings and information. */
@ExtendWith(ApplicationExtension.class)
class PCGenFrameMessageAlertTest
{
	@Start
	void start(Stage stage)
	{
		// Only starts the FX toolkit; each test builds its own alert.
	}

	@Test
	void messageAlert_should_showOnlyTheMessageWithoutAGenericHeader() throws Exception
	{
		Alert alert = asyncFx(() -> PCGenFrame.messageAlert(
				Alert.AlertType.ERROR, "PCGen", "Cannot raise stat above 18", new Rectangle()))
				.get(15, TimeUnit.SECONDS);

		assertEquals(Alert.AlertType.ERROR, alert.getAlertType());
		assertEquals("PCGen", alert.getTitle());
		assertNull(alert.getHeaderText(), "The default 'Error' header repeats nothing useful");
		assertEquals("Cannot raise stat above 18", alert.getContentText());
	}

	@Test
	void messageAlert_should_centerOverThePcgenWindow() throws Exception
	{
		Rectangle owner = new Rectangle(100, 200, 800, 600);
		double[] center = asyncFx(() -> {
			Alert alert = PCGenFrame.messageAlert(Alert.AlertType.WARNING, "PCGen", "Message", owner);
			alert.show();
			double[] result = {alert.getX() + alert.getWidth() / 2, alert.getY() + alert.getHeight() / 2};
			alert.close();
			return result;
		}).get(15, TimeUnit.SECONDS);

		assertEquals(owner.getCenterX(), center[0], 1.0, "Horizontally centered on the PCGen window");
		assertEquals(owner.getCenterY(), center[1], 1.0, "Vertically centered on the PCGen window");
	}
}
