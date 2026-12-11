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
package plugin.lsttokens;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import pcgen.cdom.base.CDOMObject;
import pcgen.core.Equipment;
import pcgen.core.PCTemplate;
import pcgen.persistence.PersistenceLayerException;
import pcgen.rules.persistence.CDOMLoader;
import pcgen.rules.persistence.token.CDOMPrimaryToken;

import plugin.lsttokens.testsupport.AbstractGlobalTokenTestCase;
import plugin.lsttokens.testsupport.CDOMTokenLoader;
import plugin.lsttokens.testsupport.ConsolidationRule;

import org.junit.jupiter.api.Test;

class MoveLstTest extends AbstractGlobalTokenTestCase
{
	private final CDOMPrimaryToken<CDOMObject> token = new MoveLst();
	private final CDOMTokenLoader<PCTemplate> loader = new CDOMTokenLoader<>();

	@Override
	public CDOMLoader<PCTemplate> getLoader()
	{
		return loader;
	}

	@Override
	public Class<PCTemplate> getCDOMClass()
	{
		return PCTemplate.class;
	}

	@Override
	public CDOMPrimaryToken<CDOMObject> getReadToken()
	{
		return token;
	}

	@Override
	public CDOMPrimaryToken<CDOMObject> getWriteToken()
	{
		return token;
	}

	/** MOVE has been legal on Equipment since 2009 (a1e05ce15c). */
	@Test
	void testValidOnEquipment()
	{
		assertTrue(token.parseToken(primaryContext, new Equipment(), "Fly,40").passed());
	}

	@Test
	void testInvalidInputEmpty()
	{
		assertFalse(parse(""));
		assertNoSideEffects();
	}

	@Test
	void testInvalidInputOneItem()
	{
		assertFalse(parse("Normal"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidInputNoValue()
	{
		assertFalse(parse("Normal,"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidInputOnlyValue()
	{
		assertFalse(parse(",30"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidInputTwoComma()
	{
		assertFalse(parse("Normal,,30"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidInputThreeItems()
	{
		assertFalse(parse("Normal,30,Darkvision"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidInputNegativeMovement()
	{
		assertFalse(parse("Normal,-30"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidInputNaNMovement()
	{
		assertFalse(parse("Normal,Foo"));
		assertNoSideEffects();
	}

	@Test
	void testRoundRobinSimple() throws PersistenceLayerException
	{
		runRoundRobin("Walk,30");
	}

	@Test
	void testRoundRobinZero() throws PersistenceLayerException
	{
		runRoundRobin("Darkvision,0");
	}

	@Test
	void testRoundRobinMultiple() throws PersistenceLayerException
	{
		runRoundRobin("Darkvision,0,Walk,30");
	}

	@Override
	protected String getLegalValue()
	{
		return "Darkvision,0";
	}

	@Override
	protected String getAlternateLegalValue()
	{
		return "Low-Light,0,Walk,30";
	}

	@Override
	protected ConsolidationRule getConsolidationRule()
	{
		return new ConsolidationRule.AppendingConsolidation(',');
	}
}
