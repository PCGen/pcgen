/*
 * This library is free software; you can redistribute it and/or modify it under
 * the terms of the GNU Lesser General Public License as published by the Free
 * Software Foundation; either version 2.1 of the License, or (at your option)
 * any later version.
 *
 * This library is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this library; if not, write to the Free Software Foundation, Inc.,
 * 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */
package pcgen.gui2.facade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import pcgen.core.Campaign;
import pcgen.core.Globals;
import pcgen.core.PlayerCharacter;
import pcgen.core.Race;
import pcgen.core.prereq.PrereqHandler;
import pcgen.facade.core.DataSetFacade;
import pcgen.facade.core.UIDelegate;
import pcgen.facade.util.DefaultListFacade;
import pcgen.persistence.SourceFileLoader;
import pcgen.persistence.lst.prereq.PreParserFactory;
import pcgen.system.CharacterManager;
import pcgen.system.ConfigurationSettings;
import pcgen.system.Main;
import pcgen.system.PropertyContextFactory;
import pcgen.util.TestHelper;
import pcgen.util.chooser.ChooserFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Race-only options (favored class bonuses, race traits, feats) require the race's identity
 * fact, e.g. {@code PREFACT:1,TEMPLATES,IsHalfOrc=true}. That fact is set by a hidden
 * "Race ~ X" template, which each race's racial traits ability must apply. Uses the real
 * Pathfinder data.
 * <p>
 * Regression: half-orcs were never given "Race ~ Half-Orc", and half-elves had no
 * "Race ~ Half-Elf" template at all, so every IsHalfOrc / IsHalfElf requirement failed
 * for them.
 */
class RaceIdentityFactTest
{
	private static final String TEST_CONFIG_FILE = "config.ini.junit";

	private static final List<String> SOURCES = List.of("Core Rulebook");

	@TempDir
	static Path tempDir;

	private static DataSetFacade dataset;

	private static final UIDelegate UI = new MockUIDelegate();

	@BeforeAll
	static void loadData() throws Exception
	{
		Path settingsDir = Files.createDirectories(tempDir.resolve("testsuite"));
		TestHelper.createDummySettingsFile(tempDir.resolve(TEST_CONFIG_FILE).toString(), settingsDir.toString(),
			TestHelper.findDataFolder());
		new PropertyContextFactory(tempDir.toString())
			.registerAndLoadPropertyContext(ConfigurationSettings.getInstance(TEST_CONFIG_FILE));
		Main.loadProperties(false);
		Main.runBootstrapTasks();
		ChooserFactory.setDelegate(UI);

		List<Campaign> camps = new ArrayList<>();
		for (Campaign c : Globals.getCampaignList())
		{
			if (SOURCES.contains(c.getKeyName()))
			{
				camps.add(c);
			}
		}
		SourceFileLoader loader = new SourceFileLoader(UI, new DefaultListFacade<>(camps), "Pathfinder_RPG");
		loader.run();
		dataset = loader.getDataSetFacade();
		assertNotNull(dataset);
	}

	@ParameterizedTest(name = "{0} has {1}={2}")
	@CsvSource({
		"Half-Orc, IsHalfOrc, true",
		"Human, IsHalfOrc, false",
		"Human, IsHuman, true",
		"Half-Elf, IsHalfElf, true",
		"Human, IsHalfElf, false",
	})
	void raceIdentityFact(String raceKey, String fact, boolean expected) throws Exception
	{
		CharacterFacadeImpl character = (CharacterFacadeImpl) CharacterManager.createNewCharacter(UI, dataset);
		character.getTheCharacter().setFileName("race-identity-" + raceKey + ".pcg");
		Race race = Globals.getContext().getReferenceContext().silentlyGetConstructedCDOMObject(Race.class, raceKey);
		assertNotNull(race, raceKey);
		character.setRace(race);

		PlayerCharacter pc = character.getTheCharacter();
		boolean passes = PrereqHandler.passes(
			PreParserFactory.getInstance().parse("PREFACT:1,TEMPLATES," + fact + "=true"), pc, null);
		assertEquals(expected, passes, raceKey + " " + fact);
	}
}
