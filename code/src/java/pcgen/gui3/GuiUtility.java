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

package pcgen.gui3;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Window;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import javax.swing.SwingUtilities;

import javafx.application.Platform;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Parent;
import javafx.scene.Scene;

public final class GuiUtility
{
	private GuiUtility()
	{
	}

	/**
	 * During the conversion to JavaFX we have a mix of JavaFX and Swing components
	 * This provides a way to convert from JavaFX to Swing.
	 * Note that the painting happens "eventually" and thus when the function returned
	 * there is no guarantee that the component has any size yet.
	 * @param parent a javafx Parent to be shown as a swing node
	 * @return a jfxpanel that eventually gets painted as the parent container
	 */
	public static JFXPanel wrapParentAsJFXPanel(Parent parent)
	{
		GuiAssertions.assertIsNotJavaFXThread();
		JFXPanel jfxPanel = new JFXPanel();
		Platform.runLater(() -> {
			Scene scene = new Scene(parent);
			jfxPanel.setScene(scene);
		});
		return jfxPanel;
	}

	public static <T> T runOnJavaFXThreadNow(Supplier<T> supplier)
	{
		GuiAssertions.assertIsNotJavaFXThread();
		return CompletableFuture.supplyAsync(supplier, Platform::runLater).join();
	}

	/**
	 * Gives every {@link JFXPanel} under the given container a preferred size matching its
	 * laid-out scene, so a subsequent Swing {@code pack()} does not collapse it.
	 *
	 * <p>{@link #wrapParentAsJFXPanel} sets the scene on the FX thread "eventually", so a
	 * {@code JFXPanel} reports a near-zero preferred size until that happens — packing a
	 * dialog before then squeezes the embedded form. This forces a synchronous FX layout
	 * and copies the resulting size back onto the EDT. Must be called off the FX thread,
	 * before {@code pack()}.
	 *
	 * @param container the Swing container to search for embedded JFXPanels
	 */
	public static void sizeEmbeddedJFXPanels(Container container)
	{
		GuiAssertions.assertIsNotJavaFXThread();
		for (JFXPanel panel : findJFXPanels(container))
		{
			Dimension size = runOnJavaFXThreadNow(() -> {
				Scene scene = panel.getScene();
				if (scene == null)
				{
					return null;
				}
				Parent root = scene.getRoot();
				root.applyCss();
				root.layout();
				return new Dimension((int) Math.ceil(root.prefWidth(-1)), (int) Math.ceil(root.prefHeight(-1)));
			});
			if (size != null)
			{
				runOnEdtNow(() -> panel.setPreferredSize(size));
			}
		}
	}

	private static List<JFXPanel> findJFXPanels(Container container)
	{
		List<JFXPanel> panels = new ArrayList<>();
		for (Component component : container.getComponents())
		{
			if (component instanceof JFXPanel jfxPanel)
			{
				panels.add(jfxPanel);
			}
			else if (component instanceof Container childContainer)
			{
				panels.addAll(findJFXPanels(childContainer));
			}
		}
		return panels;
	}

	/**
	 * Disables the Swing window containing {@code host}, so an FX window opened from an embedded
	 * view is effectively modal: JavaFX modality does not disable Swing windows. Does nothing
	 * when {@code host} is null or not in a window.
	 *
	 * <p>Call on the JavaFX thread. The Swing work runs later on the EDT, because on macOS the
	 * FX thread is the AppKit thread and must not wait for the EDT. The returned action
	 * re-enables the window; run it once the FX window has closed, for example in
	 * {@code finally}.
	 *
	 * @param host the Swing component embedding the view, or null
	 * @return an action that re-enables the disabled window
	 */
	public static Runnable disableWindowOf(Component host)
	{
		if (host == null)
		{
			return () -> { };
		}
		AtomicReference<Window> disabled = new AtomicReference<>();
		SwingUtilities.invokeLater(() -> {
			Window window = SwingUtilities.getWindowAncestor(host);
			if (window != null && window.isEnabled())
			{
				window.setEnabled(false);
				disabled.set(window);
			}
		});
		return () -> SwingUtilities.invokeLater(() -> {
			Window window = disabled.getAndSet(null);
			if (window != null)
			{
				window.setEnabled(true);
			}
		});
	}

	private static void runOnEdtNow(Runnable runnable)
	{
		if (SwingUtilities.isEventDispatchThread())
		{
			runnable.run();
			return;
		}
		try
		{
			SwingUtilities.invokeAndWait(runnable);
		}
		catch (final InvocationTargetException | InterruptedException e)
		{
			Thread.currentThread().interrupt();
		}
	}
}
