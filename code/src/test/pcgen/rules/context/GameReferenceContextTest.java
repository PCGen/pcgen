/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 * Distributed under the GNU Lesser General Public License, version 2.1 or later.
 */
package pcgen.rules.context;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import pcgen.cdom.base.BasicClassIdentity;
import pcgen.core.PointBuyMethod;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies that {@link GameReferenceContext} can forget an imported object.
 * See CODE-2537: a removed purchase method was re-written to the config file
 * because {@code forget} was a silent no-op on this context.
 */
class GameReferenceContextTest
{
	private GameReferenceContext context;

	@BeforeEach
	void setUp()
	{
		context = GameReferenceContext.createGameReferenceContext();
	}

	@Test
	void importedObjectCanBeForgotten()
	{
		PointBuyMethod method = new PointBuyMethod();
		method.setName("TestMethod");
		context.importObject(method);
		assertTrue(
			context.silentlyGetConstructedCDOMObject(PointBuyMethod.class, "TestMethod") != null,
			"method should be present after import");

		boolean forgot = context.forget(method);

		assertTrue(forgot, "forget should report that the object was removed");
		assertFalse(
			context.silentlyGetConstructedCDOMObject(PointBuyMethod.class, "TestMethod") != null,
			"method should be gone from the context after forget");
	}

	@Test
	void hasManufacturerReflectsWhetherAManufacturerExists()
	{
		assertFalse(
			context.hasManufacturer(BasicClassIdentity.getIdentity(PointBuyMethod.class)),
			"no manufacturer should exist before any object is imported");

		PointBuyMethod method = new PointBuyMethod();
		method.setName("TestMethod");
		context.importObject(method);

		assertTrue(
			context.hasManufacturer(BasicClassIdentity.getIdentity(PointBuyMethod.class)),
			"a manufacturer should be reported as present once an object is imported");
	}
}
