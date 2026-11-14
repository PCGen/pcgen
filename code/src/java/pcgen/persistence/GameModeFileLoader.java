/*
 * Copyright 2010 Connor Petty <cpmeister@users.sourceforge.net>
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
package pcgen.persistence;

import java.io.File;
import java.io.FilenameFilter;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;

import pcgen.cdom.base.Constants;
import pcgen.cdom.content.TabInfo;
import pcgen.core.AbilityCategory;
import pcgen.core.CustomData;
import pcgen.core.GameMode;
import pcgen.core.PaperInfo;
import pcgen.core.PointBuyCost;
import pcgen.core.PointBuyMethod;
import pcgen.core.PointBuyMethodReader;
import pcgen.core.RuleCheck;
import pcgen.core.SystemCollections;
import pcgen.core.UnitSet;
import pcgen.persistence.lst.BioSetLoader;
import pcgen.persistence.lst.EquipIconLoader;
import pcgen.persistence.lst.EquipSlotLoader;
import pcgen.persistence.lst.GameModeLoader;
import pcgen.persistence.lst.LevelLoader;
import pcgen.persistence.lst.LoadInfoLoader;
import pcgen.persistence.lst.LocationLoader;
import pcgen.persistence.lst.LstFileLoader;
import pcgen.persistence.lst.LstLineFileLoader;
import pcgen.persistence.lst.MigrationLoader;
import pcgen.persistence.lst.PointBuyLoader;
import pcgen.persistence.lst.SimpleLoader;
import pcgen.persistence.lst.SimplePrefixLoader;
import pcgen.persistence.lst.SizeAdjustmentLoader;
import pcgen.persistence.lst.StatsAndChecksLoader;
import pcgen.persistence.lst.TraitLoader;
import pcgen.rules.context.LoadContext;
import pcgen.rules.persistence.CodeControlLoader;
import pcgen.system.ConfigurationSettings;
import pcgen.system.LanguageBundle;
import pcgen.system.PCGenTask;
import pcgen.util.Logging;
import pcgen.util.enumeration.Tab;

public class GameModeFileLoader extends PCGenTask
{
	private static final FilenameFilter GAME_MODE_FILE_FILTER = (aFile, aString) -> {
		try
		{
			final File d = new File(aFile, aString);

			if (d.isDirectory())
			{
				// the directory must contain a "miscinfo.lst" file and a "statsandchecks.lst" file to be
				// a complete gameMode
				return new File(d, "statsandchecks.lst").exists() && new File(d, "miscinfo.lst").exists();
			}
		}
		catch (SecurityException e)
		{
			Logging.errorPrint("GameModes.listGameFiles", e);
		}

		return false;
	};

	@Override
	public String getMessage()
	{
		return LanguageBundle.getString("in_taskLoadGameModes"); //$NON-NLS-1$
	}

	@Override
	public void run()
	{
		String[] gameFiles = GameModeFileLoader.getGameFilesList();
		if ((gameFiles != null) && (gameFiles.length > 0))
		{
			setMaximum(gameFiles.length + 1);
			loadGameModes(gameFiles);
		}
	}

	/**
	 * Get a list of all the directories in system/gameModes/
	 * that contain a file named statsandchecks.lst and miscinfo.lst
	 * @return game files list
	 */
	private static String[] getGameFilesList()
	{
		final String aDirectory = ConfigurationSettings.getSystemsDir() + File.separator + "gameModes" + File.separator;

		return new File(aDirectory).list(GAME_MODE_FILE_FILTER);
	}

	private static UnitSet DEFAULT_UNIT_SET;
	private final LstLineFileLoader ruleCheckLoader = new SimpleLoader<>(RuleCheck.class);
	private final LstLineFileLoader loadInfoLoader = new LoadInfoLoader();
	private final LstLineFileLoader eqSlotLoader = new EquipSlotLoader();
	private final LstLineFileLoader paperLoader = new SimplePrefixLoader<>(PaperInfo.class, "NAME");
	private final LstLineFileLoader pointBuyLoader = new PointBuyLoader();
	private final LstLineFileLoader traitLoader = new TraitLoader();
	private final LstLineFileLoader locationLoader = new LocationLoader();
	private final LstLineFileLoader sizeLoader = new SizeAdjustmentLoader();
	private final LstLineFileLoader statCheckLoader = new StatsAndChecksLoader();
	private final LstLineFileLoader migrationLoader = new MigrationLoader();
	private final LstLineFileLoader bioLoader = new BioSetLoader();
	private final LstLineFileLoader equipIconLoader = new EquipIconLoader();
	private final LstLineFileLoader codeControlLoader = new CodeControlLoader();

	private void loadGameModes(String[] gameFiles)
	{
		SystemCollections.clearGameModeList();
		File gameModeDir = new File(ConfigurationSettings.getSystemsDir(), "gameModes");
		int progress = 0;

		for (final String gameFile : gameFiles)
		{
			File specGameModeDir = new File(gameModeDir, gameFile);
			File miscInfoFile = new File(specGameModeDir, "miscinfo.lst");

			GameModeFileLoader.loadGameModeMiscInfo(gameFile, miscInfoFile.toURI())
				.ifPresentOrElse((GameMode gameMode) -> {
					String gmName = gameMode.getName();
					//SettingsHandler.setGame(gmName);
					LoadContext context = gameMode.getModeContext();
					loadGameModeInfoFile(gameMode, new File(specGameModeDir, "level.lst").toURI(), "level");
					loadGameModeInfoFile(gameMode, new File(specGameModeDir, "rules.lst").toURI(), "rules");

					// Load equipmentslot.lst
					GameModeFileLoader.loadGameModeLstFile(context, eqSlotLoader, gmName, gameFile, "equipmentslots.lst");

					// Load paperInfo.lst
					GameModeFileLoader.loadGameModeLstFile(context, paperLoader, gmName, gameFile, "paperInfo.lst");

					// Load bio files
					GameModeFileLoader.loadGameModeLstFile(context, traitLoader, gmName, gameFile,
							"bio" + File.separator + "traits.lst");
					GameModeFileLoader.loadGameModeLstFile(context, locationLoader, gmName, gameFile,
							"bio" + File.separator + "locations.lst");

					// Load load.lst and check for completeness
					GameModeFileLoader.loadGameModeLstFile(context, loadInfoLoader, gmName, gameFile, "load.lst");

					// Load sizeAdjustment.lst
					GameModeFileLoader.loadGameModeLstFile(context, sizeLoader, gmName, gameFile, "sizeAdjustment.lst",
							false);

					// Load statsandchecks.lst
					GameModeFileLoader.loadGameModeLstFile(context, statCheckLoader, gmName, gameFile, "statsandchecks.lst",
							false);

					// Load equipIcons.lst
					GameModeFileLoader.loadGameModeLstFile(context, equipIconLoader, gmName, gameFile, "equipIcons.lst");

					GameModeFileLoader.loadGameModeLstFile(context, codeControlLoader, gmName, gameFile, "codeControl.lst");

					// Load pointbuymethods.lst
					loadPointBuyFile(context, gameFile, gmName);
					for (final PointBuyCost pbc : context.getReferenceContext()
							.getConstructedCDOMObjects(PointBuyCost.class))
					{
						gameMode.addPointBuyStatCost(pbc);
					}

					// Load migration.lst
					GameModeFileLoader.loadGameModeLstFile(context, migrationLoader, gmName, gameFile, "migration.lst");

					GameModeFileLoader.loadGameModeLstFile(context, bioLoader, gmName, gameFile,
							"bio" + File.separator + "biosettings.lst");
				}, () -> Logging.log(Level.WARNING, "There is no data for game mode: " + gameFile
						+ ", and the URI: " +  miscInfoFile.toURI()));

			progress++;
			setProgress(progress);
		}

		SystemCollections.sortGameModeList();
	}

	/**
	 * Load a game mode file.
	 * First try the game mode directory. If that fails, try
	 * reading the file from the default game mode directory.
	 * @param lstFileLoader the Loader object for the type of file.
	 * @param gameModeName the game mode
	 * @param gameModeFolderName the name of the folder that the game mode is located in
	 * @param lstFileName the lst file to load
	 */
	private static void loadGameModeLstFile(LoadContext context, LstLineFileLoader lstFileLoader, String gameModeName,
		String gameModeFolderName, String lstFileName)
	{
		loadGameModeLstFile(context, lstFileLoader, gameModeName, gameModeFolderName, lstFileName, true);
	}

	/**
	 * Load a game mode file.
	 * First try the game mode directory. If that fails, try
	 * reading the file from the default game mode directory.
	 * @param lstFileLoader the Loader object for the type of file.
	 * @param gameModeName the game mode
	 * @param gameModeFolderName the name of the folder that the game mode is located in
	 * @param lstFileName the lst file to load
	 * @param showMissing show the missing file as a warning. Some files are optional and shouldn't generate a warning
	 * @return true if the file was loaded, false if it was missing.
	 */
	private static boolean loadGameModeLstFile(LoadContext context, LstLineFileLoader lstFileLoader,
		String gameModeName, String gameModeFolderName, String lstFileName, final boolean showMissing)
	{
		File gameModeDir = new File(ConfigurationSettings.getSystemsDir(), "gameModes");

		try
		{
			File specGameModeDir = new File(gameModeDir, gameModeFolderName);
			File gameModeFile = new File(specGameModeDir, lstFileName);
			if (gameModeFile.exists())
			{
				lstFileLoader.loadLstFile(context, gameModeFile.toURI(), gameModeName);
				return true;
			}
		}
		catch (final PersistenceLayerException ple)
		{
			//This is OK, grab the default
		}

		try
		{
			File specGameModeDir = new File(gameModeDir, "default");
			File gameModeFile = new File(specGameModeDir, lstFileName);
			if (gameModeFile.exists())
			{
				lstFileLoader.loadLstFile(context, gameModeFile.toURI(), gameModeName);
				return true;
			}
		}
		catch (final PersistenceLayerException ple2)
		{
			if (showMissing)
			{
				Logging.errorPrint("Warning: game mode " + gameModeName + " is missing file " + lstFileName);
			}
		}
		return false;
	}

	private void loadGameModeInfoFile(GameMode gameMode, URI uri, String aType)
	{
		try
		{
			LstFileLoader.readFromURI(uri)
					.ifPresentOrElse((String data) -> {
						String[] fileLines = data.split(LstFileLoader.LINE_SEPARATOR_REGEXP);
						String xpTable = "";
						for (int i = 0; i < fileLines.length; i++)
						{
							String aLine = fileLines[i];

							// Ignore commented-out and empty lines
							if (aLine.isEmpty() || (aLine.charAt(0) == '#'))
							{
								continue;
							}

							if (aType.equals("level"))
							{
								xpTable = LevelLoader.parseLine(gameMode, aLine, i + 1, uri, xpTable);
							} else if (aType.equals("rules"))
							{
								try
								{
									ruleCheckLoader.parseLine(gameMode.getModeContext(), aLine, uri);
								} catch (final PersistenceLayerException e)
								{
									Logging.errorPrint(
											LanguageBundle.getFormattedString(
													"Errors.LstSystemLoader.loadGameModeInfoFile", //$NON-NLS-1$
													uri, e.getMessage()));
								}
							}
						}
					}, () -> Logging.log(Level.WARNING, "There was no data in the URI: " + uri));
		}
		catch (final PersistenceLayerException ple)
		{
			Logging.errorPrint(
				LanguageBundle.getFormattedString(
					"Errors.LstSystemLoader.loadGameModeInfoFile", //$NON-NLS-1$
				uri, ple.getMessage()));
		}
	}

	private static Optional<GameMode> loadGameModeMiscInfo(String aName, URI uri)
	{
		try
		{
			return LstFileLoader.readFromURI(uri)
					.map((String data) -> {
						String[] fileLines = data.split(LstFileLoader.LINE_SEPARATOR_REGEXP);

						GameMode gameMode = new GameMode(aName);
						SystemCollections.addToGameModeList(gameMode);
						gameMode.getModeContext().getReferenceContext().importObject(AbilityCategory.FEAT);

						for (int i = 0; i < fileLines.length; i++)
						{
							String aLine = fileLines[i];

							// Ignore commented-out and empty lines
							if (aLine.isEmpty() || (aLine.charAt(0) == '#'))
							{
								continue;
							}

							GameModeLoader.parseMiscGameInfoLine(gameMode, aLine, uri, i + 1);
						}

						// Record how the FEAT category was configured
						AbilityCategory feat = new AbilityCategory();
						feat.copyFields(AbilityCategory.FEAT);
						gameMode.setFeatTemplate(feat);

						int[] dieSizes = gameMode.getDieSizes();
						if (dieSizes == null || dieSizes.length == 0)
						{
							final int[] defaultDieSizes = {1, 2, 3, 4, 6, 8, 10, 12, 20, 100, 1000};
							gameMode.setDieSizes(defaultDieSizes);
							Logging.log(Logging.LST_ERROR, "GameMode (" + gameMode.getName()
									+ ") : MiscInfo.lst did not contain any valid DIESIZES. " + "Using the system default DIESIZES.");
						}
						addDefaultUnitSet(gameMode);
						addDefaultTabInfo(gameMode);
						gameMode.applyPreferences();
						return gameMode;
					});
		}
		catch (final PersistenceLayerException ple)
		{
			Logging.errorPrint(
				LanguageBundle.getFormattedString(
					"Errors.LstSystemLoader.loadGameModeInfoFile", //$NON-NLS-1$
				uri, ple.getMessage()));
			return Optional.empty();
		}
	}

	/**
	 * Load the purchase mode/point buy definitions from either the new location
	 * under the custom sources folder, or in the old location with the game
	 * mode.
	 *
	 * @param gameFile
	 *            The location of the game mode directory.
	 * @param gmName
	 *            The name of the game mode being loaded.
	 */
	private void loadPointBuyFile(LoadContext context, String gameFile, String gmName)
	{
		File pointBuyFile = new File(CustomData.customPurchaseModeFilePath(true, gmName));
		if (pointBuyFile.exists())
		{
			try
			{
				pointBuyLoader.loadLstFile(context, pointBuyFile.toURI(), gmName);
				// A custom file replaces the bundled cost curve, but standard
				// methods must still be available (and protected). Re-add any
				// standard method the custom file does not already define.
				Path bundled = PointBuyMethodReader.bundledFile(
					ConfigurationSettings.getSystemsDir(), gameFile);
				mergeStandardMethods(context, pointBuyLoader, bundled);
				return;
			}
			catch (final PersistenceLayerException e)
			{
				// Ignore - its OK if the file cannot be loaded
			}
		}
		if (!GameModeFileLoader.loadGameModeLstFile(context, pointBuyLoader, gmName, gameFile,
			"pointbuymethods.lst", false))
		{
			GameModeFileLoader.loadGameModeLstFile(context, pointBuyLoader, gmName, gameFile,
				"pointbuymethods_system.lst", false);
		}
	}

	/**
	 * Import the bundled standard {@code METHOD:} lines that are not already
	 * present in the context, so standard methods stay available even when a
	 * custom override file is active. A present name is skipped (custom wins on
	 * clash); STAT lines are ignored so the custom cost curve is preserved.
	 *
	 * @param context the load context whose reference context receives the methods
	 * @param loader the point-buy loader used to parse METHOD lines
	 * @param bundledFile the bundled pointbuymethods_system.lst path
	 */
	static void mergeStandardMethods(LoadContext context, LstLineFileLoader loader, Path bundledFile)
	{
		List<PointBuyMethodReader.Entry> standard = PointBuyMethodReader.readMethods(bundledFile);
		if (standard.isEmpty())
		{
			return;
		}
		StringBuilder toImport = new StringBuilder();
		for (PointBuyMethodReader.Entry entry : standard)
		{
			boolean alreadyPresent = context.getReferenceContext()
				.silentlyGetConstructedCDOMObject(PointBuyMethod.class, entry.name()) != null;
			if (!alreadyPresent)
			{
				toImport.append("METHOD:").append(entry.name())
					.append("\tPOINTS:").append(entry.pointFormula()).append('\n');
			}
		}
		if (toImport.length() == 0)
		{
			return;
		}
		try
		{
			loader.loadLstString(context, bundledFile.toUri(), toImport.toString());
		}
		catch (final PersistenceLayerException e)
		{
			Logging.errorPrint("Could not merge standard point-buy methods from "
				+ bundledFile, e); //$NON-NLS-1$
		}
	}

	public static void addDefaultUnitSet(GameMode gameMode)
	{
		LoadContext context = gameMode.getModeContext();
		UnitSet us = context.getReferenceContext().silentlyGetConstructedCDOMObject(UnitSet.class,
			Constants.STANDARD_UNITSET_NAME);
		if (us == null)
		{
			gameMode.getModeContext().getReferenceContext().importObject(getDefaultUnitSet());
		}
	}

	private static synchronized UnitSet getDefaultUnitSet()
	{
		if (DEFAULT_UNIT_SET == null)
		{
			// create default Unit Set in case none is specified in the game mode
			DEFAULT_UNIT_SET = new UnitSet();
			DEFAULT_UNIT_SET.setName(Constants.STANDARD_UNITSET_NAME);
			DEFAULT_UNIT_SET.setInternal(true);
			DEFAULT_UNIT_SET.setHeightUnit(Constants.STANDARD_UNITSET_HEIGHT_UNIT);
			DEFAULT_UNIT_SET.setHeightFactor(Constants.STANDARD_UNITSET_HEIGHT_FACTOR);
			DEFAULT_UNIT_SET.setHeightDisplayPattern(Constants.STANDARD_UNITSET_HEIGHT_DISPLAY_PATTERN);
			DEFAULT_UNIT_SET.setDistanceUnit(Constants.STANDARD_UNITSET_DISTANCE_UNIT);
			DEFAULT_UNIT_SET.setDistanceFactor(Constants.STANDARD_UNITSET_DISTANCE_FACTOR);
			DEFAULT_UNIT_SET.setDistanceDisplayPattern(Constants.STANDARD_UNITSET_DISTANCE_DISPLAY_PATTERN);
			DEFAULT_UNIT_SET.setWeightUnit(Constants.STANDARD_UNITSET_WEIGHT_UNIT);
			DEFAULT_UNIT_SET.setWeightFactor(Constants.STANDARD_UNITSET_WEIGHT_FACTOR);
			DEFAULT_UNIT_SET.setWeightDisplayPattern(Constants.STANDARD_UNITSET_WEIGHT_DISPLAY_PATTERN);
		}
		return DEFAULT_UNIT_SET;
	}

	public static void addDefaultTabInfo(GameMode gameMode)
	{
		LoadContext context = gameMode.getModeContext();
		for (final Tab aTab : Tab.values())
		{
			TabInfo ti = context.getReferenceContext().silentlyGetConstructedCDOMObject(TabInfo.class, aTab.toString());
			if (ti == null)
			{
				ti = context.getReferenceContext().constructCDOMObject(TabInfo.class, aTab.toString());
				ti.setTabName(aTab.label());
			}
		}
	}
}
