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
