/*
 * Copyright 2016 (C) Tom Parker <thpr@users.sourceforge.net>
 * 
 * This library is free software; you can redistribute it and/or modify it under
 * the terms of the GNU Lesser General Public License as published by the Free
 * Software Foundation; either version 2.1 of the License, or (at your option)
 * any later version.
 * 
 * This library is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License for more
 * details.
 * 
 * You should have received a copy of the GNU Lesser General Public License
 * along with this library; if not, write to the Free Software Foundation, Inc.,
 * 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */
package pcgen.base.formula.inst;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import pcgen.base.formula.base.OperatorLibrary;
import pcgen.base.formula.parse.Operator;
import pcgen.base.testsupport.TestUtilities;

class FormulaUtilitiesTest
{

	@Test
	void testDepKey()
	{
		TestUtilities.invokePrivateConstructor(FormulaUtilities.class);
	}

	/** Built-in == and != compare Doubles by value, not by Double.equals. */
	@Test
	void testBuiltInEqualityComparesDoublesByValue()
	{
		OperatorLibrary opLib = FormulaUtilities.loadBuiltInOperators(new SimpleOperatorLibrary());
		assertEquals(Boolean.TRUE, opLib.evaluate(Operator.EQ, 0.0, -0.0, null));
		assertEquals(Boolean.FALSE, opLib.evaluate(Operator.NEQ, 0.0, -0.0, null));
		assertEquals(Boolean.FALSE, opLib.evaluate(Operator.EQ, Double.NaN, Double.NaN, null));
		assertEquals(Boolean.TRUE, opLib.evaluate(Operator.NEQ, Double.NaN, Double.NaN, null));
		assertEquals(Boolean.TRUE, opLib.evaluate(Operator.EQ, 3, 3.0, null));
		assertEquals(Boolean.TRUE, opLib.evaluate(Operator.EQ, 2.5, 2.5, null));
	}
}
