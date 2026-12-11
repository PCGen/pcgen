/*
 * Copyright (c) 2007 Tom Parker <thpr@users.sourceforge.net>
 * 
 * This program is free software; you can redistribute it and/or modify it under
 * the terms of the GNU Lesser General Public License as published by the Free
 * Software Foundation; either version 2.1 of the License, or (at your option)
 * any later version.
 * 
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License for more
 * details.
 * 
 * You should have received a copy of the GNU Lesser General Public License
 * along with this library; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA
 */
package plugin.lsttokens.kit.basekit;

import static org.junit.jupiter.api.Assertions.assertFalse;

import pcgen.core.kit.BaseKit;
import pcgen.core.kit.KitGear;
import pcgen.persistence.PersistenceLayerException;
import pcgen.rules.persistence.CDOMSubLineLoader;
import pcgen.rules.persistence.token.CDOMPrimaryToken;
import plugin.lsttokens.testsupport.AbstractKitTokenTestCase;

import org.junit.jupiter.api.Test;

class OptionTokenTest extends AbstractKitTokenTestCase<BaseKit>
{

	private final OptionToken token = new OptionToken();
	private final CDOMSubLineLoader<BaseKit> loader = new CDOMSubLineLoader<>(
			"SKILL", BaseKit.class);

	@Override
	public Class<KitGear> getCDOMClass()
	{
		return KitGear.class;
	}

	@Override
	public CDOMSubLineLoader<BaseKit> getLoader()
	{
		return loader;
	}

	@Override
	public CDOMPrimaryToken<BaseKit> getToken()
	{
		return token;
	}

	@Test
	void testInvalidInputTrailing()
	{
		assertFalse(parse("Formula,"));
	}

	@Test
	void testInvalidInputStarting()
	{
		assertFalse(parse(",Formula"));
	}

	@Test
	void testInvalidInputDouble()
	{
		assertFalse(parse("Start,,Formula"));
	}

	@Test
	void testRoundRobinSimple() throws PersistenceLayerException
	{
		runRoundRobin("MinFormula");
	}

	@Test
	void testRoundRobinTwo() throws PersistenceLayerException
	{
		runRoundRobin("Exact" + getJoinCharacter() + "AnotherExact");
	}

	@Test
	void testRoundRobinComplexFormula() throws PersistenceLayerException
	{
		runRoundRobin("if(var(\"SIZE==3||SIZE==4\"),5,10)");
	}

	@Test
	void testRoundRobinComplex() throws PersistenceLayerException
	{
		runRoundRobin("1,4" + getJoinCharacter() + "56,Formula");
	}

	@Test
	void testInvalidListEnd()
	{
		assertFalse(parse("TestWP1" + getJoinCharacter()));
	}

	private static char getJoinCharacter()
	{
		return '|';
	}

	@Test
	void testInvalidListStart()
	{
		assertFalse(parse(getJoinCharacter() + "TestWP1"));
	}

	@Test
	void testInvalidListDoubleJoin()
	{
		assertFalse(parse("TestWP2" + getJoinCharacter() + getJoinCharacter()
				+ "TestWP1"));
	}
}
