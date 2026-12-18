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
package pcgen.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import pcgen.system.PCGenPropBundle;
import pcgen.system.PCGenSettings;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Exercises backup settings without loading a character or starting the UI. */
class IOHandlerBackupTest
{
	@TempDir
	private Path dir;
	private String previousDirectory;
	private String previousEnabled;

	@BeforeEach
	void configureBackups()
	{
		previousDirectory = PCGenSettings.getBackupPcgDir();
		previousEnabled = PCGenSettings.OPTIONS_CONTEXT.getProperty(PCGenSettings.OPTION_CREATE_PCG_BACKUP);
		PCGenSettings.getInstance().setProperty(PCGenSettings.BACKUP_PCG_PATH, "");
		PCGenSettings.OPTIONS_CONTEXT.setBoolean(PCGenSettings.OPTION_CREATE_PCG_BACKUP, true);
	}

	@AfterEach
	void restoreBackups()
	{
		PCGenSettings.getInstance().setProperty(PCGenSettings.BACKUP_PCG_PATH, previousDirectory);
		PCGenSettings.OPTIONS_CONTEXT.setProperty(PCGenSettings.OPTION_CREATE_PCG_BACKUP, previousEnabled);
	}

	@Test
	void partyWrite_should_backUpThePreviousVersion() throws IOException
	{
		Path target = Files.writeString(dir.resolve("party.pcp"), "previous party");

		PCGIOHandler.write(target.toFile(), List.of());

		assertEquals("previous party", Files.readString(dir.resolve("party.pcp.bak")));
		assertEquals("VERSION:" + PCGenPropBundle.getVersionNumber() + "\n\n", Files.readString(target));
	}

	@Test
	void partyWrite_should_honorDisabledBackups() throws IOException
	{
		Path target = Files.writeString(dir.resolve("party.pcp"), "previous party");
		Path backup = Files.writeString(dir.resolve("party.pcp.bak"), "older backup");
		PCGenSettings.OPTIONS_CONTEXT.setBoolean(PCGenSettings.OPTION_CREATE_PCG_BACKUP, false);

		PCGIOHandler.write(target.toFile(), List.of());

		assertEquals("older backup", Files.readString(backup));
		assertEquals("VERSION:" + PCGenPropBundle.getVersionNumber() + "\n\n", Files.readString(target));
	}

	@Test
	void partyWrite_should_keepTheOriginalWhenBackupFails() throws IOException
	{
		Path target = Files.writeString(dir.resolve("party.pcp"), "previous party");
		Path blocker = Files.writeString(dir.resolve("backups"), "not a folder");
		PCGenSettings.getInstance().setProperty(PCGenSettings.BACKUP_PCG_PATH, blocker.toString());

		assertThrows(IOException.class, () -> PCGIOHandler.write(target.toFile(), List.of()));
		assertEquals("previous party", Files.readString(target));
	}

	@Test
	void backup_should_useTheTargetDirectoryWhenUnset() throws IOException
	{
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");

		IOHandler.createBackupForFile(target.toFile());

		assertEquals("old", Files.readString(dir.resolve("hero.pcg.bak")));
		assertEquals("old", Files.readString(target));
	}

	@Test
	void backup_should_acceptABareRelativeFilename() throws IOException
	{
		Path target = Files.createTempFile(Path.of(""), "backup-test-", ".pcg");
		Path backup = Path.of(target + ".bak");
		try
		{
			Files.writeString(target, "old");
			IOHandler.createBackupForFile(target.toFile());
			assertEquals("old", Files.readString(backup));
			assertEquals("old", Files.readString(target));
		}
		finally
		{
			Files.deleteIfExists(backup);
			Files.deleteIfExists(target);
		}
	}

	@Test
	void backup_should_abortWhenTheConfiguredDirectoryIsAFile() throws IOException
	{
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		Path blocker = Files.writeString(dir.resolve("backups"), "not a folder");
		PCGenSettings.getInstance().setProperty(PCGenSettings.BACKUP_PCG_PATH, blocker.toString());

		IOException failure = assertThrows(IOException.class, () -> IOHandler.createBackupForFile(target.toFile()));
		assertTrue(failure.getMessage().contains("backup"));
		assertTrue(failure.getMessage().contains("Preferences"));
		assertTrue(failure.getMessage().contains(blocker.toString()));
		assertTrue(failure.getCause() instanceof IOException);
		assertEquals("old", Files.readString(target));
		assertEquals("not a folder", Files.readString(blocker));
	}

	@Test
	void backup_should_reportInvalidPathsAsSaveErrors() throws IOException
	{
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		PCGenSettings.getInstance().setProperty(PCGenSettings.BACKUP_PCG_PATH, "invalid\0path");

		IOException failure = assertThrows(IOException.class, () -> IOHandler.createBackupForFile(target.toFile()));
		assertTrue(failure.getMessage().contains("backup"));
		assertTrue(failure.getMessage().contains("Preferences"));
		assertEquals("old", Files.readString(target));
	}
}
