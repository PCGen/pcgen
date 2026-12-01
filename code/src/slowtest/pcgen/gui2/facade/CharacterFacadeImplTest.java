/*
 * Copyright James Dempsey, 2013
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
package pcgen.gui2.facade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import pcgen.AbstractCharacterTestCase;
import pcgen.cdom.base.Constants;
import pcgen.cdom.content.RollMethod;
import pcgen.core.GameMode;
import pcgen.core.PCClass;
import pcgen.core.PlayerCharacter;
import pcgen.core.PointBuyCost;
import pcgen.core.PointBuyMethod;
import pcgen.core.SettingsHandler;
import pcgen.core.character.EquipSet;
import pcgen.facade.core.StatGenerationAction;
import pcgen.system.CharacterManager;
import plugin.lsttokens.testsupport.BuildUtilities;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The Class {@code CharacterFacadeImplTest} verifies the behaviour of
 * CharacterFacadeImpl.
 *
 * <br/>
 * 
 */

class CharacterFacadeImplTest extends AbstractCharacterTestCase
{

	private MockDataSetFacade dataset;
	private MockUIDelegate uiDelegate;

	/**
	 * Check the default equipment set created by CharacterFacadeImpl. 
	 */
	@Test
	void testDefaultEquipSet()
	{
		PlayerCharacter pc = new PlayerCharacter();
		CharacterFacadeImpl charFacade =
				new CharacterFacadeImpl(pc, uiDelegate, dataset);
		assertNotNull(charFacade, "Unable to create CharacterFacadeImpl");
		EquipSet defaultEquipSet =
				pc.getEquipSetByIdPath(EquipSet.DEFAULT_SET_PATH);
		assertNotNull(defaultEquipSet, "Unable to find default equip set");
		assertEquals(EquipSet.DEFAULT_SET_PATH, defaultEquipSet.getIdPath(), "Incorrect id of the default equip set");
	}

	@Test
	void testStatGenerationActionPerMethod()
	{
		PlayerCharacter pc = new PlayerCharacter();
		CharacterFacadeImpl charFacade =
				new CharacterFacadeImpl(pc, uiDelegate, dataset);
		GameMode game = dataset.getGameMode();

		game.setRollMethod(Constants.CHARACTER_STAT_METHOD_USER);
		assertEquals(StatGenerationAction.DISABLED, charFacade.getStatGenerationAction(),
				"User-rolled must disable the button");

		game.setRollMethod(Constants.CHARACTER_STAT_METHOD_ALL_THE_SAME);
		assertEquals(StatGenerationAction.SET, charFacade.getStatGenerationAction(),
				"All-the-same must offer Set");

		game.setRollMethod(Constants.CHARACTER_STAT_METHOD_PURCHASE);
		assertEquals(StatGenerationAction.DISABLED, charFacade.getStatGenerationAction(),
				"Purchase mode must disable the button");

		game.setRollMethod(Constants.CHARACTER_STAT_METHOD_ROLLED);
		assertEquals(StatGenerationAction.DISABLED, charFacade.getStatGenerationAction(),
				"Rolled without a selected rolling method must disable the button");
	}

	@Test
	void testStatGenerationActionRolledWithMethodOffersRoll()
	{
		PlayerCharacter pc = new PlayerCharacter();
		CharacterFacadeImpl charFacade =
				new CharacterFacadeImpl(pc, uiDelegate, dataset);
		GameMode game = dataset.getGameMode();

		// Construct a rolling method in the mode's reference context under a known
		// name, then select it; setRollMethodExpressionByName resolves it via
		// silentlyGetConstructedCDOMObject and sets both ROLLED and activeRollMethod.
		game.getModeContext().getReferenceContext()
				.constructCDOMObject(RollMethod.class, "TestRoll");
		game.setRollMethodExpressionByName("TestRoll");

		assertNotNull(game.getCurrentRollingMethod(),
				"Selected rolling method must be resolved");
		assertEquals(Constants.CHARACTER_STAT_METHOD_ROLLED, game.getRollMethod(),
				"Selecting a rolling method must switch the mode to Rolled");
		assertEquals(StatGenerationAction.ROLL, charFacade.getStatGenerationAction(),
				"Rolled with a selected rolling method must offer Roll");
	}

	@Test
	void testStatGenerationActionLeveledCharacterIsDisabled()
	{
		GameMode game = dataset.getGameMode();

		PCClass aClass = new PCClass();
		aClass.setName("TestClass");
		game.getModeContext().getReferenceContext().importObject(aClass);

		PlayerCharacter pc = new PlayerCharacter();
		pc.incrementClassLevel(1, aClass, true, true);

		CharacterFacadeImpl charFacade =
				new CharacterFacadeImpl(pc, uiDelegate, dataset);

		// All-the-same is SET for a level-0 character, so it proves the leveled
		// guard overrides the method rather than coinciding with a DISABLED method.
		game.setRollMethod(Constants.CHARACTER_STAT_METHOD_ALL_THE_SAME);
		assertEquals(StatGenerationAction.DISABLED, charFacade.getStatGenerationAction(),
				"A character with class levels must disable the button regardless of method");
	}

	@Test
	void refreshingStatGenerationActions_should_keepEachCharactersBudget()
	{
		GameMode game = dataset.getGameMode();
		PointBuyCost cost = new PointBuyCost();
		cost.setName("10");
		cost.setBuyCost(0);
		game.addPointBuyStatCost(cost);
		PointBuyMethod method = game.getModeContext().getReferenceContext()
				.constructCDOMObject(PointBuyMethod.class, "Budget25");
		method.setPointFormula("25");
		game.setPurchaseMethodName("Budget25");

		PlayerCharacter pc = new PlayerCharacter();
		CharacterFacadeImpl charFacade = new CharacterFacadeImpl(pc, uiDelegate, dataset);
		pc.setPointBuyPoints(17);
		PartyFacadeImpl party = (PartyFacadeImpl) CharacterManager.getCharacters();
		party.addElement(charFacade);
		try
		{
			CharacterManager.refreshStatGenerationActions();
		}
		finally
		{
			party.removeElement(charFacade);
		}
		assertEquals(17, pc.getPointBuyPoints(),
				"Refreshing what the Summary tab shows must not replace a character's saved budget");
	}

	@Test
	void statGenerationActionRef_should_followARollingMethodChosenForRolled()
	{
		PlayerCharacter pc = new PlayerCharacter();
		CharacterFacadeImpl charFacade = new CharacterFacadeImpl(pc, uiDelegate, dataset);
		GameMode game = dataset.getGameMode();
		game.setRollMethod(Constants.CHARACTER_STAT_METHOD_ROLLED);
		charFacade.refreshStatGenerationAction();
		assertEquals(StatGenerationAction.DISABLED, charFacade.getStatGenerationActionRef().get(),
				"Rolled without a rolling method cannot roll");

		// The method stays ROLLED, so only the action, not the method number, changes.
		game.getModeContext().getReferenceContext().constructCDOMObject(RollMethod.class, "TestRoll");
		game.setRollMethodExpressionByName("TestRoll");
		charFacade.refreshStatGenerationAction();
		assertEquals(StatGenerationAction.ROLL, charFacade.getStatGenerationActionRef().get(),
				"Choosing a rolling method must publish Roll");
	}

	@BeforeEach
	@Override
	public void setUp() throws Exception
	{
		super.setUp();
		dataset = new MockDataSetFacade(SettingsHandler.getGameAsProperty().get());
		dataset.addAbilityCategory(BuildUtilities.getFeatCat());
		uiDelegate = new MockUIDelegate();
	}

}
