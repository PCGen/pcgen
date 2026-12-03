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
package compare;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import pcgen.base.formula.base.ImplementedScope;
import pcgen.base.formula.base.ScopeInstance;
import pcgen.base.formula.base.VarScoped;
import pcgen.base.formula.base.VariableID;
import pcgen.base.formula.base.VariableStore;
import pcgen.base.test.InequalityTester;

/**
 * Compares stored variable values across independently constructed character scopes.
 * Variable names are case-insensitive; formats, scope names, and owning objects must
 * match. Listener registrations are runtime wiring and are not compared.
 */
final class VariableStoreInequality implements InequalityTest<VariableStore>
{

	@Override
	public String testInequality(VariableStore original, VariableStore restored,
		InequalityTester tester, String location)
	{
		List<VariableID<?>> remaining = new ArrayList<>(restored.getVariables());
		for (VariableID<?> variable : original.getVariables())
		{
			VariableID<?> match = remaining.stream().filter(candidate -> sameVariable(variable, candidate))
				.findFirst().orElse(null);
			String variableLocation = location + "/" + variable + "/" + variable.getScope().getIdentification();
			if (match == null)
			{
				return variableLocation + ": missing variable in restored store";
			}
			remaining.remove(match);
			Object expected = original.get(variable);
			Object actual = restored.get(match);
			// Arrays are valid variable values and need content comparison.
			if (!Objects.deepEquals(expected, actual))
			{
				String difference = tester.testEquality(expected, actual, variableLocation);
				if (difference != null)
				{
					return difference;
				}
			}
		}
		return remaining.isEmpty() ? null : location + ": extra variables in restored store: " + remaining;
	}

	/** Matches variable identity without relying on a ScopeInstance's object identity. */
	private static boolean sameVariable(VariableID<?> first, VariableID<?> second)
	{
		return first.getName().equalsIgnoreCase(second.getName())
			&& first.getFormatManager().equals(second.getFormatManager())
			&& sameScope(first.getScope(), second.getScope(),
				first.getScope().getImplementedScope(), second.getScope().getImplementedScope());
	}

	/** Includes supplying scopes so equal local names under different parents stay distinct. */
	private static boolean sameScope(ScopeInstance first, ScopeInstance second,
		ImplementedScope firstScope, ImplementedScope secondScope)
	{
		if (!firstScope.getName().equals(secondScope.getName()) || firstScope.isGlobal() != secondScope.isGlobal())
		{
			return false;
		}
		VarScoped firstOwner = first.getOwningObject(firstScope);
		VarScoped secondOwner = second.getOwningObject(secondScope);
		if (!firstOwner.getClass().equals(secondOwner.getClass()) || !firstOwner.equals(secondOwner))
		{
			return false;
		}
		List<ImplementedScope> firstParents = firstScope.drawsFrom();
		List<ImplementedScope> secondParents = secondScope.drawsFrom();
		if (firstParents.size() != secondParents.size())
		{
			return false;
		}
		for (int i = 0; i < firstParents.size(); i++)
		{
			if (!sameScope(first, second, firstParents.get(i), secondParents.get(i)))
			{
				return false;
			}
		}
		return true;
	}
}
