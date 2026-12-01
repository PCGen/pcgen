/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 * Distributed under the GNU Lesser General Public License, version 2.1 or later.
 */
package pcgen.gui2.facade;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Verifies when purchased ability scores count as over the purchase method's budget. */
class StatPurchaseBudgetTest
{
	@Test
	void spendingMoreThanTheBudget_should_beOverBudget()
	{
		assertTrue(StatPurchaseBudget.isOver(27, 25, true));
	}

	@Test
	void spendingTheWholeBudgetOrLess_should_notBeOverBudget()
	{
		assertFalse(StatPurchaseBudget.isOver(25, 25, true), "Exactly the budget is fine");
		assertFalse(StatPurchaseBudget.isOver(10, 25, true));
	}

	@Test
	void aCharacterPastTheLevelWherePointsCanChange_should_notBeOverBudget()
	{
		assertFalse(StatPurchaseBudget.isOver(27, 25, false),
				"Once the pool is fixed, overspending is no longer something to fix");
	}

	@Test
	void aMethodWithoutABudget_should_notBeOverBudget()
	{
		assertFalse(StatPurchaseBudget.isOver(27, 0, true), "0 means no point budget");
		assertFalse(StatPurchaseBudget.isOver(27, -1, true), "Negative means not rolled yet");
	}
}
