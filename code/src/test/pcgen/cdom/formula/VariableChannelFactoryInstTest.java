/*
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
package pcgen.cdom.formula;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import pcgen.cdom.enumeration.CharID;
import pcgen.cdom.facet.FacetLibrary;
import pcgen.cdom.facet.ScopeFacet;
import pcgen.cdom.facet.SolverManagerFacet;
import pcgen.cdom.facet.VariableStoreFacet;
import pcgen.output.channel.ChannelUtilities;

import plugin.function.testsupport.AbstractFormulaTestCase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Two characters loaded from the same data set must not share global variable
 * channels or wrappers. A global variable has the same VariableID for every
 * character, so a cache keyed on the VariableID alone handed the second character
 * the first character's channel (seen as funds shared between open characters).
 */
class VariableChannelFactoryInstTest extends AbstractFormulaTestCase
{
	private final ScopeFacet scopeFacet = FacetLibrary.getFacet(ScopeFacet.class);
	private final VariableStoreFacet variableStoreFacet =
			FacetLibrary.getFacet(VariableStoreFacet.class);
	private final SolverManagerFacet solverManagerFacet =
			FacetLibrary.getFacet(SolverManagerFacet.class);
	private CharID first;
	private CharID second;

	@BeforeEach
	@Override
	public void setUp() throws Exception
	{
		super.setUp();
		context.getVariableContext().assertLegalVariableID(
			ChannelUtilities.createVarName("Gold"), getGlobalScope(), numberManager);
		first = character(getVariableStore());
		second = character(new MonitorableVariableStore());
	}

	/** A character of the test data set, with its own variable store. */
	private CharID character(MonitorableVariableStore store)
	{
		CharID id = CharID.getID(context.getDataSetID());
		scopeFacet.set(id, getScopeInstanceFactory());
		variableStoreFacet.set(id, store);
		solverManagerFacet.set(id, context.getVariableContext().generateSolverManager(store));
		return id;
	}

	@SuppressWarnings("unchecked")
	private VariableChannel<Number> gold(CharID id)
	{
		return (VariableChannel<Number>) context.getVariableContext().getGlobalChannel(id, "Gold");
	}

	@Test
	void testGlobalChannelIsPerCharacter()
	{
		VariableChannel<Number> firstGold = gold(first);
		VariableChannel<Number> secondGold = gold(second);
		assertNotSame(firstGold, secondGold);

		firstGold.set(150);
		assertEquals(150, gold(first).get());
		assertEquals(0, gold(second).get());

		secondGold.set(7);
		assertEquals(150, gold(first).get());
		assertEquals(7, gold(second).get());
	}

	@Test
	void testGlobalChannelIsReusedForTheSameCharacter()
	{
		assertSame(gold(first), gold(first));
	}

	@Test
	void testGlobalWrapperIsPerCharacter()
	{
		String varName = ChannelUtilities.createVarName("Gold");
		VariableWrapper<?> firstWrapper = context.getVariableContext().getGlobalWrapper(first, varName);
		VariableWrapper<?> secondWrapper = context.getVariableContext().getGlobalWrapper(second, varName);
		assertNotSame(firstWrapper, secondWrapper);
		assertSame(firstWrapper, context.getVariableContext().getGlobalWrapper(first, varName));

		gold(first).set(150);
		assertEquals(150, firstWrapper.get());
		assertEquals(0, secondWrapper.get());
	}
}
