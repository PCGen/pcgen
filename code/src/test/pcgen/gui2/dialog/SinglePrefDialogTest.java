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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.testfx.util.WaitForAsyncUtils.asyncFx;

import java.awt.event.WindowEvent;

import javax.swing.SwingUtilities;

import pcgen.gui2.prefs.PCGenPrefsPanel;
import pcgen.gui3.GuiUtility;
import pcgen.gui3.component.OKCloseButtonBar;
import pcgen.system.LanguageBundle;

import javafx.embed.swing.JFXPanel;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;

/** Verifies the display behavior of the single-preference dialog. */
@ExtendWith(ApplicationExtension.class)
@DisabledIfSystemProperty(named = "java.awt.headless", matches = "true",
		disabledReason = "JDialog needs a real AWT display")
class SinglePrefDialogTest
{
	private SinglePrefDialog dialog;
	private JFXPanel form;
	private int applyCount;

	@AfterEach
	void tearDown() throws Exception
	{
		if (dialog != null)
		{
			SwingUtilities.invokeAndWait(dialog::dispose);
		}
	}

	@BeforeEach
	void setUp() throws Exception
	{
		LanguageBundle.getString("");
		PCGenPrefsPanel panel = new PCGenPrefsPanel()
		{
			@Override
			public String getTitle()
			{
				return "Test";
			}

			@Override
			public void applyOptionValuesToControls()
			{
			}

			@Override
			public void setOptionsBasedOnControls()
			{
				applyCount++;
			}
		};
		SwingUtilities.invokeAndWait(() -> {
			form = GuiUtility.wrapParentAsJFXPanel(new VBox());
			panel.add(form);
			dialog = new SinglePrefDialog(null, panel);
		});
	}

	@Test
	void dialog_shouldNotBeResizable()
	{
		assertFalse(dialog.isResizable());
	}

	@Test
	void ok_shouldApplyThePanelAndReportThePress() throws Exception
	{
		assertFalse(dialog.isOkPressed(), "Nothing is pressed before the user acts");
		asyncFx(() -> footerButtons().getOkButton().fire()).get();
		// The handler hands the Swing work to the EDT; wait for it.
		SwingUtilities.invokeAndWait(() -> { });
		assertTrue(dialog.isOkPressed(), "OK must be reported to the caller");
		assertEquals(1, applyCount, "OK must apply the panel's controls");
	}

	@Test
	void cancel_shouldNeitherApplyNorReportOk() throws Exception
	{
		asyncFx(() -> footerButtons().getCancelButton().fire()).get();
		SwingUtilities.invokeAndWait(() -> { });
		assertFalse(dialog.isOkPressed(), "Cancel is not OK");
		assertEquals(0, applyCount, "Cancel must not apply the panel's controls");
		assertFalse(dialog.isDisplayable(), "Cancel must dispose the dialog");
	}

	@Test
	void okAfterCancel_shouldNotApply() throws Exception
	{
		// Both clicks are handled on FX before the EDT runs the first one.
		asyncFx(() -> {
			footerButtons().getCancelButton().fire();
			footerButtons().getOkButton().fire();
		}).get();
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(0, applyCount, "Once cancelled, a later OK must not apply");
		assertFalse(dialog.isOkPressed());
	}

	@Test
	void doubleOk_shouldApplyOnce() throws Exception
	{
		asyncFx(() -> {
			footerButtons().getOkButton().fire();
			footerButtons().getOkButton().fire();
		}).get();
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(1, applyCount, "A second OK must not apply again");
	}

	@Test
	void okAfterEscape_shouldNotApply() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING)));
		asyncFx(() -> footerButtons().getOkButton().fire()).get();
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(0, applyCount, "Closing the window cancels; a later OK must not apply");
		assertFalse(dialog.isOkPressed());
	}

	private OKCloseButtonBar footerButtons()
	{
		JFXPanel footer = (JFXPanel) dialog.getContentPane().getComponent(1);
		return (OKCloseButtonBar) footer.getScene().getRoot().lookup(".button-bar");
	}

	@Test
	void embeddedSurfaces_shouldMatchTheDialogBackground() throws Exception
	{
		var swing = dialog.getContentPane().getBackground();
		Color expected = Color.rgb(swing.getRed(), swing.getGreen(), swing.getBlue());
		JFXPanel footer = (JFXPanel) dialog.getContentPane().getComponent(1);
		asyncFx(() -> {
			for (JFXPanel embedded : new JFXPanel[] {form, footer})
			{
				var scene = embedded.getScene();
				scene.getRoot().applyCss();
				assertEquals(expected, scene.getFill());
				assertEquals(expected, ((Region) scene.getRoot()).getBackground().getFills().getFirst().getFill());
			}
		}).get();
	}

	@Test
	void footerButtons_shouldHaveSpaceBelowThem() throws Exception
	{
		JFXPanel footer = (JFXPanel) dialog.getContentPane().getComponent(1);
		int[] bottom = new int[1];
		SwingUtilities.invokeAndWait(() -> {
			dialog.validate();
			bottom[0] = dialog.getContentPane().getHeight() - footer.getY();
		});
		asyncFx(() -> {
			var root = footer.getScene().getRoot();
			root.applyCss();
			root.layout();
			for (var node : root.lookupAll(".button"))
			{
				Button button = (Button) node;
				double buttonBottom = button.localToScene(button.getLayoutBounds()).getMaxY();
				assertTrue(bottom[0] - buttonBottom >= 8,
					"Each footer button needs at least 8 pixels below it");
			}
		}).get();
	}
}
