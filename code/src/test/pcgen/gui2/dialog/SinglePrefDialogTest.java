/*
 * Copyright 2026 the PCGen Project.
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */
package pcgen.gui2.dialog;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.testfx.util.WaitForAsyncUtils.asyncFx;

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
	private boolean applied;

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
				applied = true;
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
		assertTrue(applied, "OK must apply the panel's controls");
	}

	@Test
	void cancel_shouldNeitherApplyNorReportOk() throws Exception
	{
		asyncFx(() -> footerButtons().getCancelButton().fire()).get();
		SwingUtilities.invokeAndWait(() -> { });
		assertFalse(dialog.isOkPressed(), "Cancel is not OK");
		assertFalse(applied, "Cancel must not apply the panel's controls");
		assertFalse(dialog.isDisplayable(), "Cancel must dispose the dialog");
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
