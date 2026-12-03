/*
 * Copyright (c) 2013 Tom Parker <thpr@users.sourceforge.net>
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
package pcgen.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import pcgen.cdom.enumeration.PCStringKey;
import pcgen.cdom.enumeration.SkillCost;
import pcgen.cdom.util.CControl;
import pcgen.core.Deity;
import pcgen.core.GameMode;
import pcgen.core.Language;
import pcgen.core.NoteItem;
import pcgen.core.PCAlignment;
import pcgen.core.PCClass;
import pcgen.core.PCTemplate;
import pcgen.core.Race;
import pcgen.core.SettingsHandler;
import pcgen.core.SizeAdjustment;
import pcgen.core.Skill;
import pcgen.core.analysis.SkillRankControl;
import pcgen.core.prereq.Prerequisite;
import pcgen.core.prereq.PrerequisiteOperator;
import pcgen.core.prereq.PrerequisiteTestFactory;
import pcgen.io.testsupport.AbstractSaveRestoreTest;
import pcgen.output.channel.ChannelUtilities;
import pcgen.output.channel.compat.AlignmentCompat;

import plugin.lsttokens.CskillLst;
import plugin.lsttokens.pcclass.HdToken;
import plugin.lsttokens.race.SizeToken;
import plugin.lsttokens.skill.ExclusiveToken;
import plugin.pretokens.test.PreStatTester;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;


/** Exercises character persistence with explicit assertions as well as facet-cache comparisons. */
class BasicSaveRestoreTest extends AbstractSaveRestoreTest
{

	@Test
	void testBoilerplateOnly()
	{
		finishLoad();
		runRoundRobin(null);
	}

	@Test
	void testDeity()
	{
		Deity deity = create(Deity.class, "MyDeity");
		finishLoad();
		ChannelUtilities.setControlledChannel(id, CControl.DEITYINPUT, deity);
		runRoundRobin(null);
		assertEquals(deity, ChannelUtilities.readControlledChannel(reloadedPC.getCharID(), CControl.DEITYINPUT));
	}

	@Test
	void testDeityAddRemove()
	{
		Deity deity = create(Deity.class, "MyDeity");
		finishLoad();
		Deity none = (Deity) ChannelUtilities.readControlledChannel(id, CControl.DEITYINPUT);
		ChannelUtilities.setControlledChannel(id, CControl.DEITYINPUT, deity);
		assertEquals(deity, ChannelUtilities.readControlledChannel(id, CControl.DEITYINPUT));
		ChannelUtilities.setControlledChannel(id, CControl.DEITYINPUT, none);
		runRoundRobin(null);
		assertEquals(none, ChannelUtilities.readControlledChannel(reloadedPC.getCharID(), CControl.DEITYINPUT));
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8})
	void testAlignment(int index)
	{
		PCAlignment alignment = List.of(lg, ln, le, ng, tn, ne, cg, cn, ce).get(index);
		finishLoad();
		AlignmentCompat.setCurrentAlignment(id, alignment);
		runRoundRobin(null);
		assertEquals(alignment, AlignmentCompat.getCurrentAlignment(reloadedPC.getCharID()));
	}

	@Test
	void testAlignmentAddRemove()
	{
		finishLoad();
		PCAlignment none = AlignmentCompat.getCurrentAlignment(id);
		AlignmentCompat.setCurrentAlignment(id, le);
		assertEquals(le, AlignmentCompat.getCurrentAlignment(id));
		AlignmentCompat.setCurrentAlignment(id, none);
		runRoundRobin(null);
		assertEquals(none, AlignmentCompat.getCurrentAlignment(reloadedPC.getCharID()));
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8})
	void testRacialSize(int index)
	{
		SizeAdjustment size = List.of(fine, diminutive, tiny, small, medium, large, huge, gargantuan, colossal)
			.get(index);
		Race race = create(Race.class, "SizedRace");
		assertTrue(new SizeToken().parseToken(context, race, size.getKeyName()).passed());
		finishLoad();
		pc.setRace(race);
		assertEquals(size, pc.getSizeAdjustment());
		runRoundRobin(null);
		assertEquals(race, reloadedPC.getRace());
		assertEquals(size, sizeFacet.get(reloadedPC.getCharID()));
		assertEquals(size, reloadedPC.getSizeAdjustment());
	}

	@Test
	void testRaceChoice()
	{
		Race race = create(Race.class, "ChoosingRace");
		Language language = create(Language.class, "Elven");
		assertTrue(context.processToken(race, "CHOOSE", "LANG|Elven"));
		finishLoad();
		pc.setRace(race);
		assertEquals(language, raceFacet.get(id, race));
		runRoundRobin(null);
		assertEquals(race, reloadedPC.getRace());
		assertEquals(language, raceFacet.get(reloadedPC.getCharID(), race));
	}

	@Test
	void testTemplate()
	{
		PCTemplate template = create(PCTemplate.class, "MyTemplate");
		finishLoad();
		pc.addTemplate(template);
		runRoundRobin(null);
	}

	@Test
	void testTemplateAddRemove()
	{
		PCTemplate template = create(PCTemplate.class, "MyTemplate");
		finishLoad();
		runWriteRead(false);
		pc.addTemplate(template);
		pc.removeTemplate(template);
		checkEquality();
	}

	@Test
	void testSpellBook()
	{
		finishLoad();
		pc.addSpellBook("MyBook");
		runRoundRobin(null);
	}

	@Test
	void testSpellBookAddRemove()
	{
		finishLoad();
		runWriteRead(false);
		pc.addSpellBook("MyBook");
		pc.delSpellBook("MyBook");
		checkEquality();
	}

	@Test
	void testCharacterType()
	{
		final GameMode gameMode = SettingsHandler.getGameAsProperty().get();
		gameMode.setCharacterTypeList(Arrays.asList("Default",
				"MyType"));
		finishLoad();
		ChannelUtilities.setControlledChannel(pc.getCharID(),
			CControl.CHARACTERTYPE, "MyType");
		runRoundRobin(null);
	}

	@Test
	void testNotes()
	{
		finishLoad();
		pc.addNotesItem(new NoteItem(1, -1, "NoteName", "NoteValue"));
		runRoundRobin(null);
	}

	@Test
	void testNotesAddRemove()
	{
		finishLoad();
		NoteItem item = new NoteItem(1, -1, "NoteName", "NoteValue");
		pc.addNotesItem(item);
		pc.removeNote(item);
		runRoundRobin(null);
	}

	@Test
	void testSkill()
	{
		create(Skill.class, "MySkill");
		finishLoad();
		runRoundRobin(null);
	}

	@ParameterizedTest(name = "{0}, ranks={1}, qualified={2}")
	@MethodSource("skillScenarios")
	void testSkillState(SkillCost cost, double ranks, boolean qualified)
	{
		PCClass pcClass = create(PCClass.class, "SkillClass");
		assertTrue(new HdToken().parseToken(context, pcClass, "6").passed());
		Skill skill = create(Skill.class, "RankedSkill");
		assertTrue(new ExclusiveToken().parseToken(context, skill, cost == SkillCost.EXCLUSIVE ? "YES" : "NO")
			.passed());
		if (cost == SkillCost.CLASS)
		{
			assertTrue(new CskillLst().parseToken(context, pcClass, skill.getKeyName()).passed());
		}
		PrerequisiteTestFactory.getInstance().register(new PreStatTester());
		Prerequisite prerequisite = new Prerequisite();
		prerequisite.setKind("STAT");
		prerequisite.setKey("STR");
		prerequisite.setOperator(PrerequisiteOperator.GTEQ);
		prerequisite.setOperand("13");
		skill.addPrerequisite(prerequisite);
		finishLoad();
		pc.incrementClassLevel(1, pcClass);
		pc.setHP(pc.getActiveClassLevel(pcClass, 0), 4);
		// Existing ranks must survive even when a skill is no longer purchasable.
		if (ranks > 0)
		{
			assertEquals("", SkillRankControl.modRanks(ranks, pcClass, true, pc, skill));
		}
		pc.setStat(str, qualified ? 14 : 10);
		assertEquals(cost, pc.getSkillCostForClass(skill, pcClass));
		assertEquals(qualified, skill.qualifies(pc, skill));
		runRoundRobin(() -> reloadedPC.getSpellSupport(pcClass));
		PCClass restoredClass = reloadedPC.getClassKeyed(pcClass.getKeyName());
		assertEquals(cost, reloadedPC.getSkillCostForClass(skill, restoredClass));
		assertEquals(qualified, skill.qualifies(reloadedPC, skill));
		assertEquals(ranks, SkillRankControl.getTotalRank(reloadedPC, skill).doubleValue());
		if (ranks > 0)
		{
			assertTrue(skillFacet.contains(reloadedPC.getCharID(), skill));
			assertEquals(ranks, reloadedPC.getSkillRankForClass(skill, restoredClass));
		}
	}

	/** Covers ranked and unranked skills across all costs and both prerequisite outcomes. */
	private static Stream<Arguments> skillScenarios()
	{
		return Stream.of(SkillCost.CLASS, SkillCost.CROSS_CLASS, SkillCost.EXCLUSIVE)
			.flatMap(cost -> Stream.of(0.0, cost == SkillCost.CROSS_CLASS ? 1.5 : 2.0)
				.flatMap(ranks -> Stream.of(false, true).map(qualified -> Arguments.of(cost, ranks, qualified))));
	}

	@ParameterizedTest
	@EnumSource(value = PCStringKey.class, names = {"NAME", "CITY", "DESCRIPTION", "BIO", "GMNOTES"})
	void testCharacterText(PCStringKey key)
	{
		finishLoad();
		String value = "Mélisande | [name:value] & <notes>";
		pc.setStringFor(key, value);
		runRoundRobin(null);
		assertEquals(value, reloadedPC.getDisplay().getSafeStringFor(key));
	}

	@ParameterizedTest
	@MethodSource("channelValues")
	void testChannelValue(CControl control, Object value)
	{
		finishLoad();
		ChannelUtilities.setControlledChannel(id, control, value);
		runRoundRobin(null);
		assertEquals(value, ChannelUtilities.readControlledChannel(reloadedPC.getCharID(), control));
	}

	/** Uses nondefault values for channels previously hidden by the ignored variable store. */
	private static Stream<Arguments> channelValues()
	{
		return Stream.of(
			Arguments.of(CControl.AGEINPUT, 37),
			Arguments.of(CControl.HEIGHTINPUT, 183),
			Arguments.of(CControl.GOLDINPUT, new BigDecimal("1234.50")),
			Arguments.of(CControl.HAIRCOLORINPUT, "Copper | [red] & gold"),
			Arguments.of(CControl.HAIRSTYLEINPUT, "Braided: très long"),
			Arguments.of(CControl.SKINCOLORINPUT, "Bronze <warm>"));
	}

	@Test
	void testStatRank()
	{
		finishLoad();
		pc.setStat(str, 14);
		pc.setStat(intel, 15);
		pc.setStat(wis, 16);
		pc.setStat(dex, 17);
		pc.setStat(con, 18);
		pc.setStat(cha, 19);
		runRoundRobin(null);
		assertEquals(14, reloadedPC.getStat(str));
		assertEquals(15, reloadedPC.getStat(intel));
		assertEquals(16, reloadedPC.getStat(wis));
		assertEquals(17, reloadedPC.getStat(dex));
		assertEquals(18, reloadedPC.getStat(con));
		assertEquals(19, reloadedPC.getStat(cha));
	}

	@Test
	void testClass()
	{
		PCClass cl = create(PCClass.class, "MyClass");
		new HdToken().parseToken(context, cl, "6");
		finishLoad();
		pc.addClass(cl);
		pc.incrementClassLevel(1, cl);
		pc.setHP(pc.getActiveClassLevel(cl, 0), 4);
		runWriteRead(false);
		//TODO need this to create the spell support :/
		reloadedPC.getSpellSupport(cl);
		checkEquality();
		assertEquals(1, classFacet.getCount(reloadedPC.getCharID()));
		assertEquals(1, classFacet.getLevel(reloadedPC.getCharID(), reloadedPC.getClassKeyed("MyClass")));
	}

}
