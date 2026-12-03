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
package pcgen.test;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import pcgen.system.Main;

/**
 * JUnit 5 extension that loads PCGen plugins exactly once per JVM, before
 * any test class that opts in runs. Replaces the boilerplate of every
 * test having to remember to load plugins from its setup hook.
 *
 * <p>This is opt-in (NOT auto-discovered). Plugin loading populates the
 * global {@code PluginFunctionLibrary}, which any newly constructed
 * {@code VariableContext} reads from at construction time — so tests
 * that build a {@code VariableContext} expecting an empty function
 * library (e.g. {@code SetSolverManagerTest}) must NOT have plugins
 * loaded. Per-class opt-in keeps that boundary explicit.
 *
 * <p>Usage: annotate the test class with
 * {@code @ExtendWith(PCGenTestEnvironment.class)}. Most test classes
 * inherit this from {@code AbstractCharacterTestCase} or
 * {@code AbstractJunit5CharacterTestCase} and don't need to add it
 * themselves.
 *
 * <p>This extension does NOT call {@link Main#loadProperties} or run
 * GameModeFileLoader / CampaignFileLoader — those need a settings file
 * that most tests don't provide. Tests that load real game data
 * (DataTest, DataLoadTest) drive that sequence themselves; everything
 * else just needs plugins registered with the various factories.
 */
public final class PCGenTestEnvironment implements BeforeAllCallback
{
	private static final ExtensionContext.Namespace NAMESPACE =
			ExtensionContext.Namespace.create(PCGenTestEnvironment.class);
	private static final String LOADED_KEY = "plugins-loaded";

	@Override
	public void beforeAll(ExtensionContext context)
	{
		// getRoot() ensures one entry across the whole JVM, not one per test class.
		context.getRoot().getStore(NAMESPACE).computeIfAbsent(LOADED_KEY, k -> {
			Main.createLoadPluginTask().run();
			return Boolean.TRUE;
		});
	}
}
