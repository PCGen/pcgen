/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 * Distributed under the GNU Lesser General Public License, version 2.1 or later.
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
