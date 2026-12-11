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

import java.net.URISyntaxException;

import pcgen.cdom.base.CDOMObject;
import pcgen.core.PCTemplate;
import pcgen.persistence.PersistenceLayerException;
import pcgen.rules.persistence.CDOMLoader;
import pcgen.rules.persistence.token.CDOMPrimaryToken;
import plugin.bonustokens.Weapon;
import plugin.lsttokens.testsupport.AbstractGlobalTokenTestCase;
import plugin.lsttokens.testsupport.CDOMTokenLoader;
import plugin.lsttokens.testsupport.ConsolidationRule;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
class NaturalAttacksLstTest extends AbstractGlobalTokenTestCase
{

	private final CDOMPrimaryToken<CDOMObject> token = new NaturalattacksLst();
	private final CDOMTokenLoader<PCTemplate> loader = new CDOMTokenLoader<>();

	@Override
	@BeforeEach
	public void setUp() throws PersistenceLayerException, URISyntaxException
	{
		super.setUp();
		addBonus(Weapon.class);
	}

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

	@ParameterizedTest(name = "rejects \"{0}\"")
	@ValueSource(strings = {
		"",                            // empty
		"Claw",                        // name only
		"Claw,Nasty",                  // name and type only
		"Claw,Nasty,*2",               // no damage
		"Claw,Nasty,*2,",              // empty damage
		",Nasty,*2,1d4",               // empty name
		"Claw,Nasty,,1d4",             // empty attack count
		"Claw,Nasty,*1,1d4|",          // trailing pipe
		"|Claw,Nasty,*1,1d4",          // leading pipe
		"Claw,Nasty.,*1,1d4",          // trailing type dot
		"Claw,.Nasty,*1,1d4",          // leading type dot
		"Claw,Nasty..Natural,*1,1d4",  // double type dot
		"Claw,Nasty.Natural,xx,1d4",   // attack count not a number
		"Claw,Nasty.Natural,2,1d4,xx", // hands not a number
		"None,Nasty,*1,1d4"            // reserved name
	})
	void testInvalid(String value)
	{
		assertFalse(parse(value));
		assertNoSideEffects();
	}

	@Test
	void testInvalidOnlyPre()
	{
		try
		{
			assertFalse(parse("PRERACE:1,Human"));
		}
		catch (IllegalArgumentException _)
		{
			// This is ok too
		}
		assertNoSideEffects();
	}

	@Test
	void testRoundRobinOne() throws PersistenceLayerException
	{
		runRoundRobin("Claw,Weapon.Natural.Melee.Piercing.Slashing,1,1d4");
	}

	@Test
	void testRoundRobinStar() throws PersistenceLayerException
	{
		runRoundRobin("Claw,Weapon.Natural.Melee.Piercing.Slashing,*2,1d4");
	}

	@Test
	void testRoundRobinOneWithSProp() throws PersistenceLayerException
	{
		runRoundRobin("Claw,Weapon.Natural.Melee.Piercing.Slashing,1,1d4,SPROP=plus poison");
	}

	@Test
	void testRoundRobinDupe() throws PersistenceLayerException
	{
		runRoundRobin("Claw,Weapon.Natural.Melee.Piercing.Slashing,*2,1d4|"
				+ "Claw,Weapon.Natural.Melee.Piercing.Slashing,*2,1d4");
	}

	@Test
	void testRoundRobinTwoWithHands() throws PersistenceLayerException
	{
		runRoundRobin("Claw,Weapon.Natural.Melee.Piercing.Slashing,*2,1d4,1|"
				+ "Bite,Weapon.Natural.Melee.Piercing.Slashing,*2,1d4");
	}

	@Override
	protected String getLegalValue()
	{
		return "Claw,Weapon.Natural.Melee.Piercing.Slashing,*2,1d4,1";
	}

	@Override
	protected String getAlternateLegalValue()
	{
		return "Bite,Weapon.Natural.Melee.Piercing.Slashing,*2,1d4";
	}

	@Override
	protected ConsolidationRule getConsolidationRule()
	{
		return new ConsolidationRule.AppendingConsolidation('|');
	}
}
