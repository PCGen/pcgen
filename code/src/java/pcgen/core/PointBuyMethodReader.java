/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 * Distributed under the GNU Lesser General Public License, version 2.1 or later.
 */
package pcgen.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import pcgen.util.Logging;

/**
 * Reads the {@code METHOD:} entries from a bundled
 * {@code pointbuymethods_system.lst}. Used to recognize the standard point-buy
 * methods independently of what a per-user custom override file contains.
 */
public final class PointBuyMethodReader
{
	private static final String METHOD_PREFIX = "METHOD:";
	private static final String POINTS_TOKEN = "POINTS:";
	private static final String GAME_MODES_DIR = "gameModes";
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
	 * or unreadable file yields an empty list (not an error).
	 *
	 * @param file the bundled pointbuymethods_system.lst path
	 * @return the standard method entries, in file order
	 */
	public static List<Entry> readMethods(Path file)
	{
		List<Entry> entries = new ArrayList<>();
		if (file == null || !Files.isRegularFile(file))
		{
			return entries;
		}
		List<String> lines;
		try
		{
			lines = Files.readAllLines(file);
		}
		catch (IOException e)
		{
			Logging.errorPrint("Could not read point-buy methods file " + file, e); //$NON-NLS-1$
			return entries;
		}
		for (String raw : lines)
		{
			String line = raw.trim();
			if (!line.startsWith(METHOD_PREFIX))
			{
				continue;
			}
			// METHOD:<name>\tPOINTS:<formula>  (tabs separate tokens)
			String[] tokens = line.split("\t");
			String name = tokens[0].substring(METHOD_PREFIX.length()).trim();
			String formula = "0"; //$NON-NLS-1$
			for (int i = 1; i < tokens.length; i++)
			{
				String token = tokens[i].trim();
				if (token.startsWith(POINTS_TOKEN))
				{
					formula = token.substring(POINTS_TOKEN.length()).trim();
				}
			}
			if (!name.isEmpty())
			{
				entries.add(new Entry(name, formula));
			}
		}
		return entries;
	}

	/**
	 * The standard methods keyed by lower-cased name, for case-insensitive
	 * membership and formula lookup.
	 *
	 * @param file the bundled pointbuymethods_system.lst path
	 * @return map of lower-cased name to point formula, in file order
	 */
	public static Map<String, String> readMethodsByLowerName(Path file)
	{
		Map<String, String> byName = new LinkedHashMap<>();
		for (Entry entry : readMethods(file))
		{
			byName.put(entry.name().toLowerCase(Locale.ROOT), entry.pointFormula());
		}
		return byName;
	}

	/**
	 * Resolve the bundled point-buy methods file for a game mode folder.
	 *
	 * @param systemsDir the systems directory (ConfigurationSettings.getSystemsDir())
	 * @param gameModeFolder the game mode's folder name under gameModes/
	 * @return the path to the bundled pointbuymethods_system.lst (may not exist)
	 */
	public static Path bundledFile(String systemsDir, String gameModeFolder)
	{
		return new File(new File(new File(systemsDir, GAME_MODES_DIR), gameModeFolder),
			SYSTEM_FILE_NAME).toPath();
	}
}
