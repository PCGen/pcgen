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
package pcgen.gui2.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.Action;

import pcgen.facade.core.CharacterFacade;
import pcgen.facade.core.CharacterLevelsFacade;
import pcgen.facade.core.StatGenerationAction;
import pcgen.facade.util.DefaultReferenceFacade;
import pcgen.system.LanguageBundle;

import org.junit.jupiter.api.Test;

/** Verifies that the Summary tab's Roll/Set button follows the character it is shown for. */
class GenerateRollsActionTest
{
	private final AtomicReference<StatGenerationAction> facadeAction =
			new AtomicReference<>(StatGenerationAction.DISABLED);
	private final DefaultReferenceFacade<StatGenerationAction> actionRef =
			new DefaultReferenceFacade<>(StatGenerationAction.DISABLED);

	@Test
	void installing_should_showTheCurrentStateOfTheCharacter()
	{
		SummaryInfoTab.GenerateRollsAction action = new SummaryInfoTab.GenerateRollsAction(character());
		assertFalse(action.isEnabled(), "Built while the method could not roll");

		// The stat method is a shared game-mode setting: it can change while this
		// character is not displayed, without any event reaching its button.
		facadeAction.set(StatGenerationAction.SET);
		action.install();

		assertTrue(action.isEnabled(), "Showing the character again must pick up the new method");
		assertEquals(LanguageBundle.getString("in_sumGenerate_Set"), action.getValue(Action.NAME));
		action.uninstall();
	}

	@Test
	void anInstalledButton_should_followTheCharactersAction()
	{
		SummaryInfoTab.GenerateRollsAction action = new SummaryInfoTab.GenerateRollsAction(character());
		action.install();

		// For example Rolled gains a rolling method: the method number stays the same.
		facadeAction.set(StatGenerationAction.ROLL);
		actionRef.set(StatGenerationAction.ROLL);

		assertTrue(action.isEnabled(), "The shown button must follow the character's action");
		assertEquals(LanguageBundle.getString("in_sumGenerate_Rolls"), action.getValue(Action.NAME));
		action.uninstall();
	}

	/** A character that supports only what the button uses. */
	private CharacterFacade character()
	{
		CharacterLevelsFacade levels = (CharacterLevelsFacade) Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[]{CharacterLevelsFacade.class},
				(_, _, _) -> null);
		return (CharacterFacade) Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[]{CharacterFacade.class},
				(_, method, _) -> switch (method.getName())
				{
					case "getStatGenerationAction" -> facadeAction.get();
					case "getCharacterLevelsFacade" -> levels;
					case "getStatGenerationActionRef" -> actionRef;
					default -> throw new UnsupportedOperationException(method.getName());
				});
	}
}
