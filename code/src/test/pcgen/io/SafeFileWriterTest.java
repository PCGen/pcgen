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
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Verifies that {@link SafeFileWriter} never leaves a partly written or missing file. */
class SafeFileWriterTest
{
	@TempDir
	private Path dir;

	@Test
	void write_should_createTheFile() throws IOException
	{
		Path target = dir.resolve("new.pcg");

		SafeFileWriter.write(target, writer -> writer.write("content"));

		assertEquals("content", Files.readString(target));
		assertEquals(List.of(target), listDir(), "No temporary file is left behind");
	}

	@Test
	void write_should_replaceExistingContent() throws IOException
	{
		Path target = dir.resolve("hero.pcg");
		Files.writeString(target, "old content that is longer than the new one");

		SafeFileWriter.write(target, writer -> writer.write("new"));

		assertEquals("new", Files.readString(target));
		assertEquals(List.of(target), listDir(), "No temporary file is left behind");
	}

	@Test
	void write_should_keepTheOriginal_when_writingFails() throws IOException
	{
		Path target = dir.resolve("hero.pcg");
		Files.writeString(target, "old");

		IOException failure = assertThrows(IOException.class, () -> SafeFileWriter.write(target, writer -> {
			writer.write("half of the new con");
			throw new IOException("disk full");
		}));

		assertEquals("disk full", failure.getMessage());
		assertEquals("old", Files.readString(target), "A failed save must not touch the existing file");
		assertEquals(List.of(target), listDir(), "The partial temporary file is removed");
	}

	@Test
	void write_should_notCreateTheFile_when_writingFails()
	{
		Path target = dir.resolve("new.pcg");

		assertThrows(IllegalStateException.class, () -> SafeFileWriter.write(target, _ -> {
			throw new IllegalStateException("cannot build the content");
		}));

		assertEquals(List.of(), listDir());
	}

	@Test
	void write_should_encodeAsUtf8() throws IOException
	{
		Path target = dir.resolve("Внаэсса.pcg");

		SafeFileWriter.write(target, writer -> writer.write("Внаэсса é"));

		assertEquals("Внаэсса é", Files.readString(target, StandardCharsets.UTF_8));
	}

	@Test
	void write_should_keepThePermissionsOfTheReplacedFile() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"), "POSIX permissions only");
		Path target = dir.resolve("hero.pcg");
		Files.writeString(target, "old");
		Set<PosixFilePermission> permissions = PosixFilePermissions.fromString("rwx------");
		Files.setPosixFilePermissions(target, permissions);

		SafeFileWriter.write(target, writer -> writer.write("new"));

		assertEquals(permissions, Files.getPosixFilePermissions(target));
	}

	@Test
	void backup_should_copyTheFileAndLeaveTheOriginal() throws IOException
	{
		Path target = dir.resolve("hero.pcg");
		Files.writeString(target, "old");
		Path backupDir = dir.resolve("backups");

		Path backup = SafeFileWriter.backup(target, backupDir);

		assertEquals(backupDir.resolve("hero.pcg.bak"), backup);
		assertEquals("old", Files.readString(backup));
		assertTrue(Files.exists(target), "The original stays in place");
		assertEquals("old", Files.readString(target));
	}

	@Test
	void backup_should_replaceAnOlderBackup() throws IOException
	{
		Path target = dir.resolve("hero.pcg");
		Files.writeString(target, "second");
		Files.writeString(dir.resolve("hero.pcg.bak"), "first");

		Path backup = SafeFileWriter.backup(target, dir);

		assertEquals("second", Files.readString(backup));
	}

	private List<Path> listDir()
	{
		try (Stream<Path> files = Files.list(dir))
		{
			return files.sorted().toList();
		}
		catch (IOException e)
		{
			throw new IllegalStateException(e);
		}
	}
}
