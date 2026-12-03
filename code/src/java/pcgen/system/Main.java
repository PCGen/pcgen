/*
 * Copyright 2009 Connor Petty <cpmeister@users.sourceforge.net>
 * Copyright 2019 Timothy Reaves <treaves@silverfieldstech.com>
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
package pcgen.system;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Collectors;
import javax.swing.JOptionPane;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.SystemUtils;
import pcgen.cdom.base.Constants;
import pcgen.cdom.formula.PluginFunctionLibrary;
import pcgen.core.CustomData;
import pcgen.core.prereq.PrerequisiteTestFactory;
import pcgen.facade.core.UIDelegate;
import pcgen.gui2.PCGenUIManager;
import pcgen.gui2.UIPropertyContext;
import pcgen.gui2.converter.TokenConverter;
import pcgen.gui3.GraphicsStartupError;
import pcgen.gui3.PanelFromResource;
import pcgen.gui3.namegen.RandomNameDialog;
import pcgen.gui3.dialog.OptionsPathDialogController;
import pcgen.gui3.preloader.PCGenPreloader;
import pcgen.io.ExportHandler;
import pcgen.persistence.CampaignFileLoader;
import pcgen.persistence.GameModeFileLoader;
import pcgen.persistence.PersistenceLayerException;
import pcgen.persistence.lst.TokenStore;
import pcgen.persistence.lst.output.prereq.PrerequisiteWriterFactory;
import pcgen.persistence.lst.prereq.PreParserFactory;
import pcgen.pluginmgr.PluginManager;
import pcgen.rules.persistence.TokenLibrary;
import pcgen.system.application.DeadlockDetectorTask;
import pcgen.system.application.LoggingUncaughtExceptionHandler;
import pcgen.system.application.PCGenLoggingDeadlockHandler;
import pcgen.util.GracefulExit;
import pcgen.util.Logging;
import pcgen.util.PJEP;

import javafx.embed.swing.JFXPanel;

/**
 * Main entry point for pcgen.
 */
public final class Main
{

	private static PropertyContextFactory configFactory;
	private static CommandLineArguments commandLineArguments = new CommandLineArguments(new String[0]);

	private Main()
	{
	}

	public static boolean shouldStartInCharacterSheet()
	{
		return commandLineArguments.getCharacterFile().isPresent();
	}

	public static Optional<String> getStartupCampaign()
	{
		return commandLineArguments.getCampaignMode();
	}

	public static Optional<File> getStartupCharacterFile()
	{
		return commandLineArguments.getCharacterFile();
	}

	private static void logSystemProps()
	{
		StringBuilder builder = new StringBuilder(System.lineSeparator() + "-- listing properties --");
		System.getProperties().forEach((key, value) -> builder.append(System.lineSeparator()).append(key).append("=").append(value));
		Logging.log(Level.CONFIG, builder.toString());
	}

	/**
	 * @param args the command line arguments
	 */
	public static void main(String... args)
	{
		Logging.log(Level.INFO, "Starting PCGen v" + PCGenPropBundle.getVersionNumber() //$NON-NLS-1$
			+ PCGenPropBundle.getAutobuildString());

		Thread.setDefaultUncaughtExceptionHandler(new LoggingUncaughtExceptionHandler());
		DeadlockDetectorTask deadlockDetectorTask = new DeadlockDetectorTask(new PCGenLoggingDeadlockHandler());
		deadlockDetectorTask.initialize();

		logSystemProps();

		commandLineArguments = parseCommands(args);

		configFactory = new PropertyContextFactory(getConfigPath());
		if (commandLineArguments.getConfigFileName().isPresent())
		{
			configFactory.registerAndLoadPropertyContext(
					ConfigurationSettings.getInstance(commandLineArguments.getConfigFileName().get()));
		}
		else
		{
			configFactory.registerAndLoadPropertyContext(ConfigurationSettings.getInstance());
		}

		if (commandLineArguments.isStartNameGenerator())
		{
			RandomNameDialog dialog = new RandomNameDialog(null);
			dialog.showAndBlock();
			GracefulExit.exit(0);
		}

		if (commandLineArguments.getExportSheet().isEmpty())
		{
			startupWithGUI();
		}
		else
		{
			shutdown(startupWithoutGUI());
		}
	}

	private static String getConfigPath()
	{
		String aPath = System.getProperty("pcgen.config"); //$NON-NLS-1$
		if (aPath != null)
		{
			// Then make sure it's an existing folder
			if (Files.isDirectory(Path.of(aPath)))
			{
				return aPath;
			}
		}
		// Otherwise return command line argument for the settings directory
		// Otherwise return user dir
		return commandLineArguments.getSettingsDir()
				.map(File::getPath)
				.orElse(SystemUtils.USER_DIR);
	}

	/**
	 * Initialize Main - must be called before any other getter can be used.
	 *
	 * @param argv the command line arguments to be parsed
	 */
	private static CommandLineArguments parseCommands(String[] argv)
	{
		CommandLineArguments result = new CommandLineArguments(argv);

		if (result.isVerbose())
		{
			Logging.setCurrentLoggingLevel(Logging.DEBUG);
		}

		return result;
	}

	private static void startupWithGUI()
	{
		// configure the UI before any type of user prompting may take place
		configureUI();
		validateEnvironment(true);
		loadProperties(true);
		initPrintPreviewFonts();

		try
		{
			// If JavaFX cannot be initialized, show a user-friendly message
			new JFXPanel();
		}
		catch (RuntimeException | LinkageError toolkitFailure)
		{
			GraphicsStartupError.reportAndExit(toolkitFailure);
		}

		PCGenPreloader splash = new PCGenPreloader();
		runBootstrapTasks(splash);
		splash.getController().setProgress(LanguageBundle.getString("in_taskInitUi"), 1.0d);
		FacadeFactory.initialize();
		PCGenUIManager.initializeGUI();
		splash.done();
		PCGenUIManager.startGUI();
	}

	private static void configureUI()
	{
		String language = ConfigurationSettings.getLanguage();
		String country = ConfigurationSettings.getCountry();
		if (StringUtils.isNotEmpty(language) && StringUtils.isNotEmpty(country))
		{
			Locale.setDefault(Locale.of(language, country));
		}
		LanguageBundle.init();
	}

	/**
	 * Check that the runtime environment is suitable for PCGen to run.
	 */
	private static void validateEnvironment(boolean useGui)
	{
		// Check our main folders are present
		String[] neededDirs = {
				ConfigurationSettings.getSystemsDir(), ConfigurationSettings.getPccFilesDir(),
				ConfigurationSettings.getPluginsDir(), ConfigurationSettings.getPreviewDir(),
				ConfigurationSettings.getOutputSheetsDir()
		};
		String missingDirs = Arrays.stream(neededDirs)
				.map(Path::of)
				.filter(Predicate.not(Files::exists))
				.map(dir -> dir.toAbsolutePath().normalize())
				.map(path -> "  " + path)
				.collect(Collectors.joining("\n"));

		if (!missingDirs.isEmpty())
		{
			String message = "This installation of PCGen is missing the following required folders:\n" + missingDirs;
			Logging.errorPrint(message);
			if (useGui)
			{
				JOptionPane.showMessageDialog(null, message + "\nPlease reinstall PCGen.", Constants.APPLICATION_NAME,
					JOptionPane.ERROR_MESSAGE);
			}
			GracefulExit.exit(1);
		}
	}

	public static void loadProperties(boolean useGui)
	{
		if (commandLineArguments.getSettingsDir().isEmpty()
				&& (ConfigurationSettings.getSystemProperty(ConfigurationSettings.SETTINGS_FILES_PATH) == null))
		{
			if (!useGui)
			{
				Logging.errorPrint("No settingsDir specified via -s in batch mode and no default exists.");
				GracefulExit.exit(1);
			}
			var panel = new PanelFromResource<>(
					OptionsPathDialogController.class,
					"OptionsPathDialog.fxml"
			);
			panel.showAndBlock(LanguageBundle.getString("in_optionsPathTitle")); //$NON-NLS-1$
		}
		PropertyContextFactory.setDefaultFactory(commandLineArguments.getSettingsDir().map(File::getPath).orElse(null));

		//Existing PropertyContexts are registered here
		PropertyContextFactory defaultFactory = PropertyContextFactory.getDefaultFactory();
		PropertyContext settingscontext = PCGenSettings.getInstance();
		defaultFactory.registerPropertyContext(settingscontext);
		defaultFactory.registerPropertyContext(UIPropertyContext.getInstance());
		defaultFactory.registerPropertyContext(LegacySettings.getInstance());
		defaultFactory.loadPropertyContexts();
		//Make savepath directory (and any missing parents) if it doesn't exist
		ensureSavePathExists(settingscontext.getProperty(PCGenSettings.PCG_SAVE_PATH));
	}

	/**
	 * Ensure the character save directory exists, creating any missing parent
	 * directories. The default save path lives under {@code ~/PCGen/characters},
	 * whose parent may not exist on a fresh install, so parents must be created
	 * too.
	 *
	 * @param savePath the configured PCG_SAVE_PATH
	 * @return whether the directory exists after this call
	 */
	static boolean ensureSavePathExists(String savePath)
	{
		Path savePathDir = Path.of(savePath);
		try
		{
			// createDirectories creates missing parents and is a no-op if it already exists.
			Files.createDirectories(savePathDir);
			return true;
		}
		catch (IOException e)
		{
			Logging.errorPrint("Unable to create PCG_SAVE_PATH " + savePathDir, e);
			return false;
		}
	}

	/**
	 * Create a task to load all system plugins.
	 *
	 * @return The task to load plugins.
	 */
	public static PCGenTask createLoadPluginTask()
	{
		String pluginsDir = ConfigurationSettings.getPluginsDir();
		PluginClassLoader loader = new PluginClassLoader(new File(pluginsDir));
		loader.addPluginLoader(TokenLibrary.getInstance());
		loader.addPluginLoader(TokenStore.inst());
		try
		{
			loader.addPluginLoader(PreParserFactory.getInstance());
		}
		catch (PersistenceLayerException ex)
		{
			Logging.errorPrint("createLoadPluginTask failed", ex);
		}
		loader.addPluginLoader(PrerequisiteTestFactory.getInstance());
		loader.addPluginLoader(PrerequisiteWriterFactory.getInstance());
		loader.addPluginLoader(PJEP.getJepPluginLoader());
		loader.addPluginLoader(ExportHandler.getPluginLoader());
		loader.addPluginLoader(TokenConverter.getPluginLoader());
		loader.addPluginLoader(PluginManager.getInstance());
		loader.addPluginLoader(PluginFunctionLibrary.getInstance());
		return loader;
	}

	/**
	 * Run the canonical post-properties bootstrap sequence: load plugins,
	 * then game modes, then campaigns. Order matters — plugins register
	 * tokens that GameModeFileLoader relies on, and game modes must exist
	 * before campaigns reference them. {@link #loadProperties} must already
	 * have run; that's why it's the caller's responsibility, not ours.
	 */
	public static void runBootstrapTasks(PCGenTaskListener... listeners)
	{
		PCGenTaskExecutor executor = new PCGenTaskExecutor();
		executor.addPCGenTask(createLoadPluginTask());
		executor.addPCGenTask(new GameModeFileLoader());
		executor.addPCGenTask(new CampaignFileLoader());
		for (PCGenTaskListener listener : listeners)
		{
			executor.addPCGenTaskListener(listener);
		}
		executor.run();
	}

	private static boolean startupWithoutGUI()
	{
		loadProperties(false);
		validateEnvironment(false);

		runBootstrapTasks();

		UIDelegate uiDelegate = new ConsoleUIDelegate();

		BatchExporter exporter = new BatchExporter(commandLineArguments.getExportSheet().map(File::getPath).orElse(null), uiDelegate);

		boolean result = true;
		if (commandLineArguments.getPartyFile().isPresent())
		{
			result = exporter.exportParty(commandLineArguments.getPartyFile().map(File::getPath).orElseThrow(),
					commandLineArguments.getOutputFile().map(File::getPath).orElse(null));
		}

		if (commandLineArguments.getCharacterFile().isPresent())
		{
			result = exporter.exportCharacter(commandLineArguments.getCharacterFile().map(File::getPath).orElseThrow(),
					commandLineArguments.getOutputFile().map(File::getPath).orElse(null));
		}

		return result;
	}

	/**
	 * Shuts PCGen down, saving settings and cleaning up temporary files before
	 * terminating the JVM. Each cleanup step is isolated so that one failure
	 * cannot prevent the others from running or leave the JVM alive.
	 *
	 * @param success whether PCGen is exiting normally
	 */
	public static void shutdown(boolean success)
	{
		try
		{
			// Lambdas, not method references, so the target class is loaded only when the
			// step body runs inside runCleanupStep's guard. A method reference resolves it
			// eagerly here, where a failure (e.g. NoClassDefFoundError) would not be caught.
			runCleanupStep("save configuration settings", () -> configFactory.savePropertyContexts());
			runCleanupStep("remove temporary export files", () -> BatchExporter.removeTemporaryFiles());
			runCleanupStep("save property contexts",
					() -> PropertyContextFactory.getDefaultFactory().savePropertyContexts());

			// Need to (possibly) write customEquipment.lst
			runCleanupStep("write custom equipment", () -> {
				if (PCGenSettings.OPTIONS_CONTEXT.getBoolean(PCGenSettings.OPTION_SAVE_CUSTOM_EQUIPMENT))
				{
					CustomData.writeCustomItems();
				}
			});
		}
		finally
		{
			GracefulExit.exit(success ? 0 : 1);
		}
	}

	/**
	 * Runs a single shutdown cleanup step, logging and swallowing any failure so
	 * that later steps and the exit itself still happen.
	 *
	 * @param description what the step does, used in the failure message
	 * @param step the cleanup action to run
	 */
	private static void runCleanupStep(String description, Runnable step)
	{
		try
		{
			step.run();
		}
		catch (Throwable t)
		{
			Logging.errorPrint("Shutdown step failed, continuing: " + description, t);
		}
	}

	private static void initPrintPreviewFonts()
	{
		GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
		Path fontDir = Path.of(ConfigurationSettings.getOutputSheetsDir(), "fonts", "NotoSans");
		try
		{
			ge.registerFont(Font.createFont(Font.TRUETYPE_FONT, fontDir.resolve("NotoSans-Regular.ttf").toFile()));
			ge.registerFont(Font.createFont(Font.TRUETYPE_FONT, fontDir.resolve("NotoSans-Bold.ttf").toFile()));
			ge.registerFont(Font.createFont(Font.TRUETYPE_FONT, fontDir.resolve("NotoSans-Italic.ttf").toFile()));
			ge.registerFont(Font.createFont(Font.TRUETYPE_FONT, fontDir.resolve("NotoSans-BoldItalic.ttf").toFile()));
		}
		catch (IOException | FontFormatException ex)
		{
			Logging.errorPrint("Unexpected exception loading fonts fo print p", ex);
		}
	}
}
