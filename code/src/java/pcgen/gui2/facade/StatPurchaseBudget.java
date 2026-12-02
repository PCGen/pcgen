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
package pcgen.gui2.facade;

/** The rule for when purchased ability scores cost more than the purchase method allows. */
final class StatPurchaseBudget
{
	private StatPurchaseBudget()
	{
	}

	/**
	 * Reports whether purchased ability scores cost more than the purchase method allows,
	 * which matters only while the pool can still be changed.
	 *
	 * @param usedPoints the points the current scores cost
	 * @param availablePoints the method's budget; 0 means none, negative means not rolled yet
	 * @param canChangePool whether the character's level still allows changing the pool
	 * @return whether the scores are over budget
	 */
	static boolean isOver(int usedPoints, int availablePoints, boolean canChangePool)
	{
		return canChangePool && availablePoints > 0 && usedPoints > availablePoints;
	}
}
