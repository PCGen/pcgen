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

import java.awt.Rectangle;

import pcgen.gui3.GuiAssertions;

import javafx.scene.control.Alert;
import javafx.stage.Window;

/**
 * Builds the message popups (errors, warnings, information) shown across PCGen, so they all
 * look the same: a title, the message as the only text, and an OK button. The generic header
 * JavaFX adds by default ("Error", "Warning", ...) is dropped, because it repeats nothing useful.
 *
 * <p>All methods must be called on the JavaFX thread. They return the alert unshown, so the
 * caller chooses {@code show()} or {@code showAndWait()}.
 */
public final class MessageAlerts
{
	private MessageAlerts()
	{
	}

	/**
	 * A message popup that belongs to no window. Prefer an owner when one is at hand.
	 *
	 * @param type the kind of message, which selects the icon
	 * @param title the window title
	 * @param message the message to show
	 * @return the alert, not yet shown
	 */
	public static Alert create(Alert.AlertType type, String title, String message)
	{
		GuiAssertions.assertIsJavaFXThread();
		Alert alert = new Alert(type, message);
		alert.setTitle(title);
		alert.setHeaderText(null);
		return alert;
	}

	/**
	 * A message popup owned by a JavaFX window: modal to it and centered over it.
	 *
	 * @param type the kind of message, which selects the icon
	 * @param title the window title
	 * @param message the message to show
	 * @param owner the JavaFX window the popup belongs to
	 * @return the alert, not yet shown
	 */
	public static Alert create(Alert.AlertType type, String title, String message, Window owner)
	{
		Alert alert = create(type, title, message);
		alert.initOwner(owner);
		return alert;
	}

	/**
	 * A message popup centered over a Swing window. A JavaFX alert cannot be owned by a
	 * Swing window, so it is positioned over the window's bounds instead.
	 *
	 * @param type the kind of message, which selects the icon
	 * @param title the window title
	 * @param message the message to show
	 * @param swingBounds the Swing window's bounds, read on the EDT
	 * @return the alert, not yet shown
	 */
	public static Alert centeredOver(Alert.AlertType type, String title, String message, Rectangle swingBounds)
	{
		Alert alert = create(type, title, message);
		// The dialog's own "shown" event fires before it has a size under showAndWait,
		// so center it when its window is shown and sized. The dialog never sets this
		// handler on its window itself.
		Window window = alert.getDialogPane().getScene().getWindow();
		window.setOnShown(_ -> {
			window.setX(swingBounds.getCenterX() - window.getWidth() / 2);
			window.setY(swingBounds.getCenterY() - window.getHeight() / 2);
		});
		return alert;
	}
}
