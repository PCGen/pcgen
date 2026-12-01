/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 * Distributed under the GNU Lesser General Public License, version 2.1 or later.
 */
package pcgen.gui3;

import java.awt.Component;

/**
 * A JavaFX controller that needs to know the Swing component embedding it, for example to
 * disable the Swing window while it shows its own modal FX window: JavaFX modality does not
 * disable Swing windows.
 */
public interface SwingHostAware
{
	/**
	 * Receives the Swing component that embeds this controller's view. Called on the JavaFX
	 * thread after the view is loaded; not called when the view is shown in a plain FX stage.
	 *
	 * @param host the embedding component; use it only on the EDT
	 */
	void setSwingHost(Component host);
}
