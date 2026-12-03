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
package pcgen.gui3.sources;

import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;

/**
 * What the caller should do with the button the source dialog closed on.
 *
 * <p>Every button in a {@code DialogPane}'s bar dismisses the dialog, because
 * {@code DialogPane.createButton} gives each one a handler that sets the result
 * and closes. The difference between them is therefore not whether the dialog
 * shuts but what the caller does next, which is decided here rather than in a
 * chain of comparisons at the call site.
 */
public final class SourceDialogOutcome
{
	private SourceDialogOutcome()
	{
	}

	/**
	 * Whether the highlighted selection should now be loaded.
	 *
	 * @param chosen the button supplied by the dialog's result
	 * @return true if the user asked to load
	 */
	public static boolean loadsSelection(ButtonType chosen)
	{
		return chosen.getButtonData() == ButtonData.OK_DONE;
	}

	/**
	 * Whether the data installer should now be opened.
	 *
	 * <p>Compared against the dialog's own button rather than by
	 * {@code ButtonData}: {@code LEFT} describes where a button sits in the bar,
	 * not what it does, so a second left-hand button would otherwise open the
	 * installer as well.
	 *
	 * @param chosen the button supplied by the dialog's result
	 * @param installData the dialog's Install Data button
	 * @return true if the user asked to install data
	 */
	public static boolean installsData(ButtonType chosen, ButtonType installData)
	{
		return chosen == installData;
	}
}
