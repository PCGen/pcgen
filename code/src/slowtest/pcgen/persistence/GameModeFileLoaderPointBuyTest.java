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
package pcgen.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import pcgen.core.PointBuyMethod;
import pcgen.persistence.lst.LstLineFileLoader;
import pcgen.persistence.lst.PointBuyLoader;
import pcgen.rules.context.ConsolidatedListCommitStrategy;
import pcgen.rules.context.LoadContext;
import pcgen.rules.context.RuntimeLoadContext;
import pcgen.rules.context.RuntimeReferenceContext;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import plugin.lsttokens.pointbuy.method.PointsToken;
import plugin.lsttokens.testsupport.TokenRegistration;

class GameModeFileLoaderPointBuyTest
{
	@BeforeEach
	void setUp() throws Exception
	{
		TokenRegistration.register(new PointsToken());
	}

	@AfterEach
	void tearDown()
	{
		TokenRegistration.clearTokens();
	}

	private static LoadContext newContext()
	{
		return new RuntimeLoadContext(RuntimeReferenceContext.createRuntimeReferenceContext(),
				new ConsolidatedListCommitStrategy());
	}

	private static void importMethodLine(LoadContext context, String line, URI uri) throws Exception
	{
		new PointBuyLoader().loadLstString(context, uri, line);
	}

	@Test
	void mergeAddsMissingStandardMethodsButKeepsCustomClashWinner(@TempDir Path dir) throws Exception
	{
		Path bundled = dir.resolve("pointbuymethods_system.lst");
		Files.writeString(bundled, """
			STAT:7\t\tCOST:-4
			METHOD:Low Fantasy\t\tPOINTS:10
			METHOD:Standard Fantasy\t\tPOINTS:15
			""");

		LoadContext context = newContext();
		URI customUri = dir.resolve("customPointBuyMethods.lst").toUri();

		importMethodLine(context, "METHOD:Vest\t\tPOINTS:10", customUri);
		importMethodLine(context, "METHOD:Standard Fantasy\t\tPOINTS:99", customUri);

		GameModeFileLoader.mergeStandardMethods(context, new PointBuyLoader(), bundled);

		assertNotNull(context.getReferenceContext()
			.silentlyGetConstructedCDOMObject(PointBuyMethod.class, "Vest"));
		assertNotNull(context.getReferenceContext()
			.silentlyGetConstructedCDOMObject(PointBuyMethod.class, "Low Fantasy"));
		PointBuyMethod std = context.getReferenceContext()
			.silentlyGetConstructedCDOMObject(PointBuyMethod.class, "Standard Fantasy");
		assertNotNull(std);
		assertEquals("99", std.getPointFormula(), "custom override must win on clash");

		assertEquals(3, context.getReferenceContext()
			.getConstructedCDOMObjects(PointBuyMethod.class).size());
	}
}
