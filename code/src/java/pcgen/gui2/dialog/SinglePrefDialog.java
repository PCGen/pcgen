/*
 * Copyright James Dempsey, 2010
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

import java.awt.BorderLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Arrays;
import java.util.List;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import pcgen.gui2.prefs.PCGenPrefsPanel;
import pcgen.gui2.tools.Utility;
import pcgen.gui3.GuiUtility;
import pcgen.gui3.component.OKCloseButtonBar;

import javafx.event.ActionEvent;
import javafx.embed.swing.JFXPanel;
import javafx.geometry.Insets;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;

/**
 * The Class {@code SinglePrefDialog} displays a single
 * preference panel to the user.
 *
 * 
 */
public final class SinglePrefDialog extends JDialog
{
	private final PCGenPrefsPanel prefsPanel;
	private boolean okPressed;
	// Set on the EDT by the first close; later OK, Cancel or close requests are ignored.
	private boolean closed;

	/**
	 * Create a new modal SinglePrefDialog to display a particular panel.
	 *  
	 * @param parent The parent frame, used for positioning and to be modal 
	 * @param prefsPanel The panel to be displayed.
	 */
	public SinglePrefDialog(JFrame parent, PCGenPrefsPanel prefsPanel)
	{
		super(parent, prefsPanel.getTitle(), true);
		setResizable(false);

		this.prefsPanel = prefsPanel;

		// JavaFX UI is built on the FX thread.
		StackPane footerContent = GuiUtility.runOnJavaFXThreadNow(() -> {
			OKCloseButtonBar controlPanel = new OKCloseButtonBar(
					this::okButtonActionPerformed,
					this::cancelButtonActionPerformed
			);
			Insets buttonPadding = new Insets(6, 14, 6, 14);
			controlPanel.getOkButton().setPadding(buttonPadding);
			controlPanel.getCancelButton().setPadding(buttonPadding);
			// ButtonBar's preferred height ignores its own padding, so the footer would be sized
			// to the buttons alone; pad a wrapper instead to keep the bar off the dialog edges.
			StackPane content = new StackPane(controlPanel);
			content.setPadding(new Insets(8, 12, 8, 12));
			return content;
		});

		this.getContentPane().setLayout(new BorderLayout());
		this.getContentPane().add(prefsPanel, BorderLayout.CENTER);
		JFXPanel footer = GuiUtility.wrapParentAsJFXPanel(footerContent);
		this.getContentPane().add(footer, BorderLayout.PAGE_END);
		prefsPanel.setBackground(getContentPane().getBackground());
		prefsPanel.applyOptionValuesToControls();
		// The embedded JavaFX panels set their scenes on the FX thread "eventually", so
		// their preferred size is not yet known; size them before packing or the dialog
		// collapses the form to a near-zero height.
		GuiUtility.sizeEmbeddedJFXPanels(this.getContentPane());
		var swingBackground = prefsPanel.getBackground();
		Color background = Color.rgb(swingBackground.getRed(), swingBackground.getGreen(), swingBackground.getBlue());
		Background fill = Background.fill(background);
		// Read the Swing component tree here on the EDT; only the FX scenes change on FX.
		List<JFXPanel> embeddedForms = Arrays.stream(prefsPanel.getComponents())
				.filter(JFXPanel.class::isInstance)
				.map(JFXPanel.class::cast)
				.toList();
		GuiUtility.runOnJavaFXThreadNow(() -> {
			footerContent.setBackground(fill);
			footer.getScene().setFill(background);
			for (JFXPanel embedded : embeddedForms)
			{
				embedded.getScene().setFill(background);
				if (embedded.getScene().getRoot() instanceof Region root)
				{
					root.setBackground(fill);
				}
			}
			return null;
		});
		pack();
		// Escape and the window's close button cancel through the same single close.
		setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
		addWindowListener(new WindowAdapter()
		{
			@Override
			public void windowClosing(WindowEvent e)
			{
				close(false);
			}
		});
		Utility.installEscapeCloseOperation(this);
	}

	// The buttons fire on the FX thread, which on macOS is also the AppKit thread; calling Swing
	// there deadlocks dispose(), so the dialog work runs on the EDT.
	private void cancelButtonActionPerformed(final ActionEvent actionEvent)
	{
		SwingUtilities.invokeLater(() -> close(false));
	}

	private void okButtonActionPerformed(final ActionEvent actionEvent)
	{
		SwingUtilities.invokeLater(() -> close(true));
	}

	/**
	 * Closes the dialog once, applying the panel only for OK. OK, Cancel, Escape and the window's
	 * close button all end here on the EDT, so a click queued behind another one is ignored.
	 *
	 * @param apply whether to apply the panel's controls
	 */
	private void close(boolean apply)
	{
		if (closed)
		{
			return;
		}
		closed = true;
		if (apply)
		{
			prefsPanel.setOptionsBasedOnControls();
			okPressed = true;
		}
		dispose();
	}

	/**
	 * Reports whether the dialog was closed with OK, which applied the panel's controls.
	 *
	 * @return {@code true} after OK, {@code false} after Cancel or Escape
	 */
	public boolean isOkPressed()
	{
		return okPressed;
	}

}
