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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserDefinedFileAttributeView;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import org.apache.commons.lang3.SystemUtils;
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
	void write_should_supportLongTargetNames() throws IOException
	{
		Path target = dir.resolve("a".repeat(216) + ".pcg");
		Files.writeString(target, "old");

		SafeFileWriter.write(target, writer -> writer.write("new"));

		assertEquals("new", Files.readString(target));
		assertEquals(List.of(target), listDir());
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
	void write_should_notReportFailureAfterReplacementWhenDirectorySyncIsDenied() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"));
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(dir);
		try
		{
			Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("-wx------"));
			assumeTrue(!Files.isReadable(dir), "Requires a user subject to directory permissions");
			assertDoesNotThrow(() -> SafeFileWriter.write(target, writer -> writer.write("new")));
			assertEquals("new", Files.readString(target));
		}
		finally
		{
			Files.setPosixFilePermissions(dir, permissions);
		}
		assertEquals(List.of(target), listDir());
	}

	@Test
	void write_should_cleanUpAfterAnError() throws IOException
	{
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		AssertionError failure = new AssertionError("content failed");

		assertSame(failure, assertThrows(AssertionError.class, () -> SafeFileWriter.write(target, writer -> {
			writer.write("partial");
			throw failure;
		})));
		assertEquals("old", Files.readString(target));
		assertEquals(List.of(target), listDir());
	}

	@Test
	void write_should_preserveTheCauseWhenCleanupFails() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"));
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		Set<PosixFilePermission> originalPermissions = Files.getPosixFilePermissions(dir);
		IOException failure = new IOException("content failed");
		try
		{
			Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("r-x------"));
			assumeTrue(!Files.isWritable(dir), "Requires a user subject to directory permissions");
			Files.setPosixFilePermissions(dir, originalPermissions);
			assertSame(failure, assertThrows(IOException.class, () -> SafeFileWriter.write(target, writer -> {
				writer.write("partial");
				Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("r-x------"));
				throw failure;
			})));
			assertEquals(1, failure.getSuppressed().length);
			assertEquals("old", Files.readString(target));
		}
		finally
		{
			Files.setPosixFilePermissions(dir, originalPermissions);
		}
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
	void write_should_restrictStagingAclsToTheDirectoryOwner() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("acl"));
		Path target = dir.resolve("hero.pcg");

		SafeFileWriter.write(target, writer -> {
			Path stage = listDir().stream().filter(Files::isDirectory).findFirst().orElseThrow();
			AclFileAttributeView view = Files.getFileAttributeView(stage, AclFileAttributeView.class);
			var owner = view.getOwner();
			var grants = view.getAcl().stream().filter(entry -> entry.type() == AclEntryType.ALLOW).toList();
			assertEquals(1, grants.size());
			assertEquals(owner, grants.getFirst().principal());
			writer.write("new");
		});

		assertEquals("new", Files.readString(target));
	}

	@Test
	void write_should_protectStagedContentBeforeApplyingFinalPermissions() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"));
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		Files.setPosixFilePermissions(target, PosixFilePermissions.fromString("rw-------"));

		SafeFileWriter.write(target, writer -> {
			writer.write("private content");
			writer.flush();
			Path stage = listDir().stream().filter(Files::isDirectory).findFirst().orElseThrow();
			assertEquals(PosixFilePermissions.fromString("rwx------"), Files.getPosixFilePermissions(stage));
			assertEquals("old", Files.readString(target));
		});

		assertEquals("private content", Files.readString(target));
		assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(target));
		assertEquals(List.of(target), listDir());
	}

	@Test
	void write_should_keepDefaultPermissionsForNewPosixFiles() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"));
		Path direct = Files.writeString(dir.resolve("direct.pcg"), "direct");
		Path target = dir.resolve("new.pcg");

		SafeFileWriter.write(target, writer -> writer.write("new"));

		assertEquals(Files.getPosixFilePermissions(direct), Files.getPosixFilePermissions(target));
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
	void write_should_updateTheReferentAndKeepTheSymlink() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"));
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		Path link = Files.createSymbolicLink(dir.resolve("link.pcg"), target.getFileName());

		SafeFileWriter.write(link, writer -> writer.write("new"));

		assertTrue(Files.isSymbolicLink(link));
		assertEquals("new", Files.readString(target));
		assertEquals("new", Files.readString(link));
	}

	@Test
	void write_should_leaveDanglingSymlinksIntact() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"));
		Path link = Files.createSymbolicLink(dir.resolve("link.pcg"), Path.of("missing.pcg"));

		assertThrows(IOException.class, () -> SafeFileWriter.write(link, writer -> writer.write("new")));
		assertTrue(Files.isSymbolicLink(link));
		assertEquals(List.of(link), listDir());
	}

	@Test
	void write_should_rejectHardLinksInsteadOfSilentlySeparatingThem() throws IOException
	{
		assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("unix"));
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		Path link = Files.createLink(dir.resolve("linked.pcg"), target);

		assertThrows(IOException.class, () -> SafeFileWriter.write(target, writer -> writer.write("new")));
		assertTrue(Files.isSameFile(target, link));
		assertEquals("old", Files.readString(link));
	}

	@Test
	void write_should_removeInheritedMacAclsFromStagingDirectories() throws Exception
	{
		assumeTrue(SystemUtils.IS_OS_MAC);
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		assertEquals(0, new ProcessBuilder("/bin/chmod", "+a",
			"everyone allow read,execute,file_inherit,directory_inherit", dir.toString())
			.inheritIO().start().waitFor());

		SafeFileWriter.write(target, writer -> {
			Path stage = listDir().stream().filter(Files::isDirectory).findFirst().orElseThrow();
			assertEquals(List.of(), readMacAcl(stage));
			writer.write("new");
		});

		assertEquals("new", Files.readString(target));
	}

	@Test
	void write_should_preserveMacAccessControlLists() throws Exception
	{
		assumeTrue(SystemUtils.IS_OS_MAC);
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		assertEquals(0, new ProcessBuilder("/bin/chmod", "+a", "everyone allow read", target.toString())
			.inheritIO().start().waitFor());
		List<String> originalAcl = readMacAcl(target);
		assertEquals(1, originalAcl.size());

		SafeFileWriter.write(target, writer -> writer.write("new"));

		assertEquals(originalAcl, readMacAcl(target));
	}

	/** Reads only ACL entries, excluding the listing's filename, owner, and timestamps. */
	private List<String> readMacAcl(Path file) throws IOException
	{
		Process process = new ProcessBuilder("/bin/ls", "-led", file.toString()).start();
		String listing = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		try
		{
			assertEquals(0, process.waitFor());
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new IOException("Interrupted while reading test ACLs", e);
		}
		return listing.lines().skip(1).toList();
	}

	@Test
	void write_should_preserveExtendedAttributes() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("user"));
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		byte[] attribute = "saved metadata".getBytes(StandardCharsets.UTF_8);
		Files.getFileAttributeView(target, UserDefinedFileAttributeView.class)
			.write("pcgen.test", ByteBuffer.wrap(attribute));

		SafeFileWriter.write(target, writer -> writer.write("new"));

		UserDefinedFileAttributeView view = Files.getFileAttributeView(target, UserDefinedFileAttributeView.class);
		ByteBuffer actual = ByteBuffer.allocate(view.size("pcgen.test"));
		view.read("pcgen.test", actual);
		assertArrayEquals(attribute, actual.array());
	}

	@Test
	void write_should_preserveCreationTimeWhereSupported() throws IOException
	{
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		FileTime creation = FileTime.fromMillis(946684800000L);
		Files.getFileAttributeView(target, BasicFileAttributeView.class).setTimes(null, null, creation);
		assumeTrue(creation.equals(Files.readAttributes(target, BasicFileAttributes.class).creationTime()),
			"Requires a filesystem that supports setting creation time");

		SafeFileWriter.write(target, writer -> writer.write("new"));

		assertEquals(creation, Files.readAttributes(target, BasicFileAttributes.class).creationTime());
	}

	@Test
	void write_should_rejectReadOnlyTargets() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"));
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		Files.setPosixFilePermissions(target, PosixFilePermissions.fromString("r--------"));
		assumeTrue(!Files.isWritable(target), "Requires a user subject to file permissions");

		assertThrows(IOException.class, () -> SafeFileWriter.write(target, writer -> writer.write("new")));
		assertEquals("old", Files.readString(target));
		assertEquals(List.of(target), listDir());
	}

	@Test
	void write_should_notReplaceTheBackupWhenContentFails() throws IOException
	{
		Path target = Files.writeString(dir.resolve("hero.pcg"), "current");
		Path backup = Files.writeString(dir.resolve("hero.pcg.bak"), "older");

		assertThrows(IOException.class, () -> SafeFileWriter.write(target, writer -> {
			writer.write("partial");
			throw new IOException("content failed");
		}, () -> SafeFileWriter.backup(target, dir)));

		assertEquals("current", Files.readString(target));
		assertEquals("older", Files.readString(backup));
	}

	@Test
	void write_should_serializeBackupAndReplacement() throws Exception
	{
		Path target = Files.writeString(dir.resolve("hero.pcg"), "old");
		CountDownLatch firstWriting = new CountDownLatch(1);
		CountDownLatch releaseFirst = new CountDownLatch(1);
		CountDownLatch secondStarted = new CountDownLatch(1);
		try (var workers = Executors.newFixedThreadPool(2))
		{
			var first = workers.submit(() -> {
				SafeFileWriter.write(target, writer -> {
					firstWriting.countDown();
					await(releaseFirst);
					writer.write("first");
				}, () -> SafeFileWriter.backup(target, dir));
				return null;
			});
			try
			{
				assertTrue(firstWriting.await(10, TimeUnit.SECONDS));
				var second = workers.submit(() -> {
					secondStarted.countDown();
					SafeFileWriter.write(target, writer -> writer.write("second"),
						() -> SafeFileWriter.backup(target, dir));
					return null;
				});
				assertTrue(secondStarted.await(10, TimeUnit.SECONDS));
				assertThrows(TimeoutException.class, () -> second.get(1, TimeUnit.SECONDS));
				releaseFirst.countDown();
				first.get(10, TimeUnit.SECONDS);
				second.get(10, TimeUnit.SECONDS);
			}
			finally
			{
				releaseFirst.countDown();
			}
		}
		assertEquals("second", Files.readString(target));
		assertEquals("first", Files.readString(dir.resolve("hero.pcg.bak")));
	}

	/** Adapts an interruptible test barrier to the content writer's checked exception contract. */
	private void await(CountDownLatch latch) throws IOException
	{
		try
		{
			if (!latch.await(10, TimeUnit.SECONDS))
			{
				throw new IOException("Timed out waiting for the test barrier");
			}
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new IOException("Interrupted at the test barrier", e);
		}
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
	void backup_should_preserveCreationAndModificationTimesWhereSupported() throws IOException
	{
		Path target = Files.writeString(dir.resolve("hero.pcg"), "current");
		Files.writeString(dir.resolve("hero.pcg.bak"), "previous backup");
		FileTime creation = FileTime.fromMillis(946684800000L);
		FileTime modified = FileTime.fromMillis(1262304000000L);
		Files.getFileAttributeView(target, BasicFileAttributeView.class).setTimes(modified, null, creation);
		assumeTrue(creation.equals(Files.readAttributes(target, BasicFileAttributes.class).creationTime()),
			"Requires a filesystem that supports setting creation time");

		Path backup = SafeFileWriter.backup(target, dir);

		BasicFileAttributes attributes = Files.readAttributes(backup, BasicFileAttributes.class);
		assertEquals(creation, attributes.creationTime());
		assertEquals(modified, attributes.lastModifiedTime());
		assertEquals(creation, Files.readAttributes(target, BasicFileAttributes.class).creationTime());
		assertEquals(modified, Files.getLastModifiedTime(target));
		assertEquals("current", Files.readString(backup));
		assertEquals("current", Files.readString(target));
		assertEquals(2, listDir().size(), "No staging directory remains");
	}

	@Test
	void backup_should_keepTheOlderBackupWhenReadingFails() throws IOException
	{
		assumeTrue(Files.getFileStore(dir).supportsFileAttributeView("posix"));
		Path target = Files.writeString(dir.resolve("hero.pcg"), "current");
		Path backup = Files.writeString(dir.resolve("hero.pcg.bak"), "previous backup");
		Files.setPosixFilePermissions(target, PosixFilePermissions.fromString("---------"));
		try
		{
			assumeTrue(!Files.isReadable(target), "Requires a user subject to file permissions");
			assertThrows(IOException.class, () -> SafeFileWriter.backup(target, dir));
			assertEquals("previous backup", Files.readString(backup));
			assertEquals(2, listDir().size(), "No partial backup or staging directory remains");
		}
		finally
		{
			Files.setPosixFilePermissions(target, PosixFilePermissions.fromString("rw-------"));
		}
		assertEquals("current", Files.readString(target));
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
