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
package pcgen.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PointBuyMethodReaderTest
{
	@Test
	void parsesMethodLinesIgnoringStatAndComments(@TempDir Path dir) throws IOException
	{
		Path file = dir.resolve("pointbuymethods_system.lst");
		Files.writeString(file, """
			# a comment
			STAT:7\t\tCOST:-4
			STAT:8\t\tCOST:-2
			METHOD:Low Fantasy\t\tPOINTS:10
			METHOD:Standard Fantasy\t\tPOINTS:15
			""");

		List<PointBuyMethodReader.Entry> entries = PointBuyMethodReader.readMethods(file);

		assertEquals(2, entries.size());
		assertEquals("Low Fantasy", entries.get(0).name());
		assertEquals("10", entries.get(0).pointFormula());
		assertEquals("Standard Fantasy", entries.get(1).name());
		assertEquals("15", entries.get(1).pointFormula());
	}

	@Test
	void lastPointsTokenWinsAndMissingPointsIsZero(@TempDir Path dir) throws IOException
	{
		Path file = dir.resolve("pointbuymethods_system.lst");
		Files.writeString(file, """
			  METHOD:Indented\tPOINTS:5\tPOINTS:7
			METHOD:No Points
			""");

		List<PointBuyMethodReader.Entry> entries = PointBuyMethodReader.readMethods(file);

		assertEquals(List.of(
			new PointBuyMethodReader.Entry("Indented", "7"),
			new PointBuyMethodReader.Entry("No Points", "0")), entries);
	}

	@Test
	void missingFileYieldsEmptyList(@TempDir Path dir)
	{
		List<PointBuyMethodReader.Entry> entries =
			PointBuyMethodReader.readMethods(dir.resolve("does-not-exist.lst"));
		assertTrue(entries.isEmpty());
	}

	@Test
	void namesSetIsCaseInsensitive(@TempDir Path dir) throws IOException
	{
		Path file = dir.resolve("pointbuymethods_system.lst");
		Files.writeString(file, "METHOD:Low Fantasy\t\tPOINTS:10\n");
		Map<String, String> byName = PointBuyMethodReader.readMethodsByLowerName(file);
		assertTrue(byName.containsKey("low fantasy"));
		assertEquals("10", byName.get("low fantasy"));
	}

	@Test
	void resolvesBundledPathUnderSystemsGameModes(@TempDir Path systemsDir) throws IOException
	{
		Path modeDir = systemsDir.resolve("gameModes").resolve("Pathfinder");
		Files.createDirectories(modeDir);
		Path expected = modeDir.resolve("pointbuymethods_system.lst");
		Files.writeString(expected, "METHOD:Low Fantasy\t\tPOINTS:10\n");

		Path resolved = PointBuyMethodReader.bundledFile(systemsDir.toString(), "Pathfinder");

		assertEquals(expected, resolved);
		assertEquals(1, PointBuyMethodReader.readMethods(resolved).size());
	}

	@Test
	void prefersPointBuyMethodsLstLikeTheGameModeLoader(@TempDir Path systemsDir) throws IOException
	{
		// Fantasy_Craft ships only pointbuymethods.lst, which the loader reads before
		// pointbuymethods_system.lst.
		Path modeDir = systemsDir.resolve("gameModes").resolve("Fantasy_Craft");
		Files.createDirectories(modeDir);
		Path expected = modeDir.resolve("pointbuymethods.lst");
		Files.writeString(expected, "METHOD:Fantasy Craft Standard\t\tPOINTS:36\n");

		Path resolved = PointBuyMethodReader.bundledFile(systemsDir.toString(), "Fantasy_Craft");

		assertEquals(expected, resolved);
		assertEquals(List.of(new PointBuyMethodReader.Entry("Fantasy Craft Standard", "36")),
			PointBuyMethodReader.readMethods(resolved));
	}
}
