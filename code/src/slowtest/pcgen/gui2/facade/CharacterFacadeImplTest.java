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
import pcgen.core.GameMode;
import pcgen.core.PlayerCharacter;
import pcgen.core.SettingsHandler;
import pcgen.core.character.EquipSet;
import pcgen.facade.core.StatGenerationAction;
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
