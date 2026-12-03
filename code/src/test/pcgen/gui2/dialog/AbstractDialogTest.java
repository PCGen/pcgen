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
package pcgen.gui2.dialog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.testfx.util.WaitForAsyncUtils.asyncFx;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import pcgen.gui3.component.OKCloseButtonBar;
import pcgen.system.LanguageBundle;

import javafx.application.Platform;
import javafx.embed.swing.JFXPanel;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;

/**
 * Verifies that the JavaFX OK/Close buttons of {@link AbstractDialog} apply on the JavaFX
 * thread but leave {@code dispose()} to the EDT: on macOS the JavaFX thread is the AppKit
 * thread, and disposing there deadlocks when the EDT is waiting for AppKit.
 */
@ExtendWith(ApplicationExtension.class)
@DisabledIfSystemProperty(named = "java.awt.headless", matches = "true",
		disabledReason = "JDialog needs a real AWT display")
class AbstractDialogTest
{
	/**
	 * Clicks return at once when the dialog closes from the EDT. Disposing on the JavaFX
	 * thread deadlocks on macOS, so without a timeout a regression would hang the test.
	 */
	private static final long FX_TIMEOUT_SECONDS = 10;

	private RecordingDialog dialog;

	@BeforeEach
	void setUp() throws Exception
	{
		LanguageBundle.getString("");
		SwingUtilities.invokeAndWait(() -> {
			dialog = new RecordingDialog();
			// A packed dialog is displayable, so disposing it is observable.
			dialog.pack();
		});
	}

	@AfterEach
	void tearDown() throws Exception
	{
		SwingUtilities.invokeAndWait(dialog::dispose);
	}

	@Test
	void ok_shouldApplyOnFxAndDisposeOnTheEdt() throws Exception
	{
		asyncFx(() -> footerButtons().getOkButton().fire()).get(FX_TIMEOUT_SECONDS, TimeUnit.SECONDS);
		SwingUtilities.invokeAndWait(() -> { });

		assertEquals(List.of(true), dialog.applyOnFxThread, "OK applies once, on the JavaFX thread");
		assertEquals(List.of(true), dialog.disposeOnEdt, "The dialog is disposed once, on the EDT");
		assertFalse(dialog.isDisplayable());
	}

	@Test
	void close_shouldDisposeOnTheEdtWithoutApplying() throws Exception
	{
		asyncFx(() -> footerButtons().getCancelButton().fire()).get(FX_TIMEOUT_SECONDS, TimeUnit.SECONDS);
		SwingUtilities.invokeAndWait(() -> { });

		assertTrue(dialog.applyOnFxThread.isEmpty(), "Close must not apply");
		assertEquals(List.of(true), dialog.disposeOnEdt, "The dialog is disposed once, on the EDT");
	}

	@Test
	void secondClick_beforeTheDialogIsGone_shouldBeIgnored() throws Exception
	{
		// Both clicks are handled on FX before the EDT disposes the dialog.
		asyncFx(() -> {
			footerButtons().getOkButton().fire();
			footerButtons().getOkButton().fire();
			footerButtons().getCancelButton().fire();
		}).get(FX_TIMEOUT_SECONDS, TimeUnit.SECONDS);
		SwingUtilities.invokeAndWait(() -> { });

		assertEquals(1, dialog.applyOnFxThread.size(), "Only the first OK applies");
		assertEquals(1, dialog.disposeOnEdt.size(), "The dialog is disposed only once");
	}

	private OKCloseButtonBar footerButtons()
	{
		JFXPanel footer = (JFXPanel) dialog.getContentPane().getComponent(1);
		return (OKCloseButtonBar) footer.getScene().getRoot();
	}

	/** Records on which thread apply and dispose run. */
	private static final class RecordingDialog extends AbstractDialog
	{
		private final List<Boolean> applyOnFxThread = new ArrayList<>();
		private final List<Boolean> disposeOnEdt = new ArrayList<>();

		private RecordingDialog()
		{
			super(null, "Test", false);
		}

		@Override
		protected JComponent getCenter()
		{
			return new JPanel();
		}

		@Override
		protected void applyButtonActionPerformed()
		{
			applyOnFxThread.add(Platform.isFxApplicationThread());
		}

		@Override
		public void dispose()
		{
			// tearDown disposes again; only count the dialog's own closing.
			if (isDisplayable() || disposeOnEdt.isEmpty())
			{
				disposeOnEdt.add(SwingUtilities.isEventDispatchThread());
			}
			super.dispose();
		}
	}
}
