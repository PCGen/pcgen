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
