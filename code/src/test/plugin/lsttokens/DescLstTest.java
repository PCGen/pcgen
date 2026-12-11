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

import java.net.URISyntaxException;

import pcgen.cdom.base.CDOMObject;
import pcgen.core.PCTemplate;
import pcgen.persistence.PersistenceLayerException;
import pcgen.rules.persistence.CDOMLoader;
import pcgen.rules.persistence.token.CDOMPrimaryToken;
import plugin.lsttokens.testsupport.AbstractGlobalTokenTestCase;
import plugin.lsttokens.testsupport.CDOMTokenLoader;
import plugin.lsttokens.testsupport.ConsolidationRule;
import plugin.lsttokens.testsupport.TokenRegistration;
import plugin.pretokens.parser.PreClassParser;
import plugin.pretokens.parser.PreRaceParser;
import plugin.pretokens.writer.PreClassWriter;
import plugin.pretokens.writer.PreRaceWriter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DescLstTest extends AbstractGlobalTokenTestCase
{
	private final CDOMPrimaryToken<CDOMObject> token = new DescLst();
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

	PreClassParser preclass = new PreClassParser();
	PreClassWriter preclasswriter = new PreClassWriter();
	PreRaceParser prerace = new PreRaceParser();
	PreRaceWriter preracewriter = new PreRaceWriter();

	@Override
	@BeforeEach
	public void setUp() throws PersistenceLayerException, URISyntaxException
	{
		super.setUp();
		TokenRegistration.register(preclass);
		TokenRegistration.register(prerace);
		TokenRegistration.register(preclasswriter);
		TokenRegistration.register(preracewriter);
	}

	@Test
	void testInvalidDoublePipe()
	{
		assertFalse(parse("SA Number %||VarF"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidEndingPipe()
	{
		assertFalse(parse("SA Number|"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidStartingPipe()
	{
		assertFalse(parse("|Var"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidVarAfterPre()
	{
		assertFalse(parse("SA % plus %|Var|PRECLASS:1,Fighter|Var2"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidOnlyPre()
	{
		assertFalse(parse("PRECLASS:1,Fighter"));
		assertNoSideEffects();
	}

	@Test
	void testInvalidParen()
	{
		assertFalse(parse("The caster gains attack, damage bonus, +(min(6,(CASTERLEVEL/3))."));
		assertNoSideEffects();
	}

	@Test
	void testGoodParentheses()
	{
		assertTrue(parse("(first)"));
	}
	
	@Test
	void testBadParentheses()
	{
		assertFalse(parse("(first"), "Missing end paren should have been flagged.");
		assertFalse(parse("first)"), "Missing start paren should have been flagged.");
		assertFalse(parse("(fir)st)"), "Missing start paren should have been flagged.");
		assertFalse(parse(")(fir(st)"), "Out of order parens should have been flagged.");
		assertNoSideEffects();
	}

	@Test
	void testRoundRobinBase() throws PersistenceLayerException
	{
		runRoundRobin("SA Number One");
	}

	@Test
	void testRoundRobinPercent() throws PersistenceLayerException
	{
		runRoundRobin("SA at 50%% effectiveness");
	}

	@Test
	void testRoundRobinVariable() throws PersistenceLayerException
	{
		runRoundRobin("SA Number %1|Variab");
	}

	@Test
	void testRoundRobinPre() throws PersistenceLayerException
	{
		runRoundRobin("SA Number One|PRECLASS:1,Fighter=1");
	}

	@Test
	void testRoundRobinDoublePre() throws PersistenceLayerException
	{
		runRoundRobin("SA Number One|PRECLASS:1,Fighter=1|PRERACE:1,Human");
	}

	@Test
	void testRoundRobinVarDoublePre() throws PersistenceLayerException
	{
		runRoundRobin("SA Number %1 before %2|Var|TwoVar|PRECLASS:1,Fighter=1|PRERACE:1,Human");
	}
	
	@Test
	void testRoundRobinNewLine() throws PersistenceLayerException
	{
		runRoundRobin("First Line&nl;Second Line.");
	}
	
	@Test
	void testRoundRobinEncoded() throws PersistenceLayerException
	{
		runMigrationRoundRobin("Hippo&colon; Awesomeness", "Hippo: Awesomeness");
	}

	@Test
	void testRoundRobinCompound() throws PersistenceLayerException
	{
		runRoundRobin(
			"SA Number %1 before %2|Var|TwoVar|PRECLASS:1,Fighter=1|PRERACE:1,Human",
			"SA Number One|PRECLASS:1,Fighter=1");
	}

	@Test
	void testRoundRobinEncode() throws PersistenceLayerException
	{
		runRoundRobin(
			"SA Number &pipe; &nl; %1 [before:] %2|Var|TwoVar|PRECLASS:1,Fighter=1|PRERACE:1,Human");
	}

	@Override
	protected String getLegalValue()
	{
		return "SA Number %1 before %2|Var|TwoVar|PRECLASS:1,Fighter=1|PRERACE:1,Human";
	}

	@Override
	protected String getAlternateLegalValue()
	{
		return "SA Number One|PRECLASS:1,Fighter=1";
	}

	@Override
	protected ConsolidationRule getConsolidationRule()
	{
		return ConsolidationRule.SEPARATE;
	}
}
