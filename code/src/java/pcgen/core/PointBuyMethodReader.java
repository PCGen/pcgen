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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import pcgen.util.Logging;

/**
 * Reads the {@code METHOD:} entries from a game mode's bundled point-buy methods
 * file. Used to recognize the standard point-buy methods independently of what a
 * per-user custom override file contains.
 */
public final class PointBuyMethodReader
{
	private static final String METHOD_PREFIX = "METHOD:";
	private static final String POINTS_TOKEN = "POINTS:";
	private static final String GAME_MODES_DIR = "gameModes";
	private static final String POINT_BUY_FILE_NAME = "pointbuymethods.lst";
	private static final String SYSTEM_FILE_NAME = "pointbuymethods_system.lst";

	private PointBuyMethodReader()
	{
	}

	/** One standard method: its name and its point formula (the POINTS value). */
	public record Entry(String name, String pointFormula)
	{
	}

	/**
	 * Parse the {@code METHOD:} lines of the given file, in file order. A missing
	 * file yields an empty list, because a game mode need not ship point-buy
	 * methods. An unreadable file is logged and yields an empty list.
	 *
	 * @param file the bundled point-buy methods file, see {@link #bundledFile}
	 * @return the standard method entries, in file order
	 */
	public static List<Entry> readMethods(Path file)
	{
		if (!Files.isRegularFile(file))
		{
			return List.of();
		}
		try
		{
			return Files.readAllLines(file).stream()
				.map(String::trim)
				.filter(line -> line.startsWith(METHOD_PREFIX))
				.map(PointBuyMethodReader::parseMethodLine)
				.toList();
		}
		catch (IOException e)
		{
			Logging.errorPrint("Could not read point-buy methods file " + file, e); //$NON-NLS-1$
			return List.of();
		}
	}

	/**
	 * Parse one trimmed {@code METHOD:<name>\tPOINTS:<formula>} line (tabs
	 * separate tokens). The last POINTS token wins; without one the formula is "0".
	 */
	private static Entry parseMethodLine(String line)
	{
		String[] tokens = line.split("\t");
		String name = tokens[0].substring(METHOD_PREFIX.length()).trim();
		String formula = Arrays.stream(tokens, 1, tokens.length)
			.map(String::trim)
			.filter(token -> token.startsWith(POINTS_TOKEN))
			.map(token -> token.substring(POINTS_TOKEN.length()).trim())
			.reduce((_, last) -> last)
			.orElse("0"); //$NON-NLS-1$
		return new Entry(name, formula);
	}

	/**
	 * The standard methods keyed by lower-cased name, for case-insensitive
	 * membership and formula lookup.
	 *
	 * @param file the bundled point-buy methods file, see {@link #bundledFile}
	 * @return map of lower-cased name to point formula, in file order
	 */
	public static Map<String, String> readMethodsByLowerName(Path file)
	{
		return readMethods(file).stream()
			.collect(Collectors.toMap(
				entry -> entry.name().toLowerCase(Locale.ROOT),
				Entry::pointFormula,
				(_, later) -> later,
				LinkedHashMap::new));
	}

	/**
	 * Resolve the bundled point-buy methods file for a game mode folder, in the
	 * order the game mode loader uses: {@code pointbuymethods.lst} (for example
	 * Fantasy_Craft), otherwise {@code pointbuymethods_system.lst}.
	 *
	 * @param systemsDir the systems directory (ConfigurationSettings.getSystemsDir())
	 * @param gameModeFolder the game mode's folder name under gameModes/
	 * @return the path to the bundled point-buy methods file (may not exist)
	 */
	public static Path bundledFile(String systemsDir, String gameModeFolder)
	{
		Path gameModeDir = Path.of(systemsDir, GAME_MODES_DIR, gameModeFolder);
		Path pointBuyFile = gameModeDir.resolve(POINT_BUY_FILE_NAME);
		return Files.isRegularFile(pointBuyFile) ? pointBuyFile : gameModeDir.resolve(SYSTEM_FILE_NAME);
	}
}
